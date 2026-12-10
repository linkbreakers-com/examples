// One SMS per recipient, each with links of that person's own, so a click says who opened it.
// Sending is left to your SMS provider: this prints each message ready to send.
import { readFileSync } from 'node:fs';
import { Configuration, LinksApi } from 'linkbreakers';

const token = process.env.LINKBREAKERS_TOKEN;
if (!token) {
  console.error('Set LINKBREAKERS_TOKEN (no account? npx -y linkbreakers-cli signup --email you@example.com)');
  process.exit(1);
}

const campaign = process.argv[2] ?? 'sms-example';
const template = readFileSync('message.txt', 'utf8').trim();
const recipients = readFileSync('recipients.csv', 'utf8')
  .trim()
  .split('\n')
  .slice(1)
  .map((line) => {
    const [phone, firstName] = line.split(',');
    return { phone: phone.trim(), firstName: (firstName ?? '').trim() };
  });

const links = new LinksApi(new Configuration({ accessToken: token, basePath: 'https://api.linkbreakers.com' }));

for (const { phone, firstName } of recipients) {
  const result = await links.linksServiceShortenText({
    shortenTextRequest: {
      text: template.replaceAll('{first_name}', firstName),
      recipient: phone,
      campaign,
    },
  });

  console.log(`To ${phone}: ${result.text}`);
  for (const link of result.links ?? []) {
    console.log(`  ${link.originalUrl} -> ${link.shortUrl}${link.reused ? ' (reused)' : ''}`);
  }
  for (const skipped of result.skipped ?? []) {
    console.error(`  Not shortened: ${skipped.originalUrl} (${skipped.reason}: ${skipped.message})`);
  }
  // Send result.text with your SMS provider here.
}
