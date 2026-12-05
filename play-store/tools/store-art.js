#!/usr/bin/env node
// Makes the Play Store graphics in play-store/ from the app's real screens:
//   screenshots/{km,en}-N-name.jpg   1080 × 1920: a caption above the framed screen
//   feature-graphic.png              1024 × 500
//
// 1. Record the raw screens (in the repository root):
//      ./gradlew recordRoborazziDebug --tests "*PlayStoreScreenshotTest"
// 2. In play-store/tools:
//      npm install
//      npx playwright install chromium
//      node store-art.js
//
// Optional arguments: node store-art.js [rawScreensDir] [kantumruyFontFilesDir] [outputDir]

const fs = require('fs');
const path = require('path');
const { chromium } = require('playwright');

const [
  shotsDir = path.join(__dirname, '../../app/src/test/screenshots'),
  fontsDir = path.join(__dirname, 'node_modules/@fontsource/kantumruy-pro/files'),
  outDir = path.join(__dirname, '..'),
] = process.argv.slice(2);
const iconPng = path.join(__dirname, '../icon-512.png');

// Pages made with setContent cannot read file:// URLs, so fonts and images go in as data URIs.
const dataUri = (file, mime) => `data:${mime};base64,${fs.readFileSync(file).toString('base64')}`;
const font = (name) => dataUri(path.join(fontsDir, name), 'font/woff2');
const KHMER_RANGE = 'U+1780-17FF,U+19E0-19FF,U+200C-200D,U+25CC';
const baseCss = `
@font-face{font-family:KP;font-weight:400;src:url(${font('kantumruy-pro-latin-400-normal.woff2')})}
@font-face{font-family:KP;font-weight:700;src:url(${font('kantumruy-pro-latin-700-normal.woff2')})}
@font-face{font-family:KP;font-weight:400;unicode-range:${KHMER_RANGE};src:url(${font('kantumruy-pro-khmer-400-normal.woff2')})}
@font-face{font-family:KP;font-weight:700;unicode-range:${KHMER_RANGE};src:url(${font('kantumruy-pro-khmer-700-normal.woff2')})}
*{margin:0;padding:0;box-sizing:border-box}
body{font-family:KP,sans-serif;-webkit-font-smoothing:antialiased;color:#f3e9d7}`;

// One entry per raw screen: [file name part, Khmer caption, English caption].
const screens = [
  ['1_home', ['ថ្ងៃខែចន្ទគតិខ្មែរ រាល់ថ្ងៃ', 'កើត រោច ខែ ព.ស. និងឆ្នាំសត្វ'],
    ['Khmer lunar date, every day', 'Lunar day and month, Buddhist Era and animal year']],
  ['2_calendar', ['ប្រតិទិនប្រចាំខែ', 'ថ្ងៃបុណ្យ កំណត់ចំណាំ និងវេនការងារ'],
    ['Your month at a glance', 'Holidays, notes and work shifts']],
  ['3_holidays', ['ថ្ងៃឈប់សម្រាក និងថ្ងៃបុណ្យ', 'ថ្ងៃឈប់សម្រាកសាធារណៈ និងបុណ្យព្រះពុទ្ធសាសនា'],
    ['Holidays and holy days', 'Cambodian public holidays and Buddhist festivals']],
  ['4_schedule', ['កាលវិភាគវេនការងារ', 'វេនថ្ងៃ វេនយប់ ការរំលឹក និងនាំចូលពីរូបភាព'],
    ['Work-shift schedule', 'Day and night shifts, reminders and photo import']],
  ['5_calendar_light', ['ពណ៌ភ្លឺ ឬងងឹត', 'ជាភាសាខ្មែរ ឬអង់គ្លេស'],
    ['Light and dark themes', 'Khmer or English · change any time in Profile']],
  ['6_profile', ['មិនចាំបាច់មានគណនី', 'ទិន្នន័យនៅលើទូរសព្ទរបស់អ្នក · ដំណឹងថ្ងៃសីល'],
    ['No account needed', 'Your data stays on your phone · Sila day notices']],
];

function screenshotHtml(lang, screenPng, title, subtitle) {
  return `<html lang="${lang}"><head><style>${baseCss}
  body{width:1080px;height:1920px;overflow:hidden;
    background:radial-gradient(ellipse at 50% 0%,#3a2a44 0%,#1a1520 60%,#120e16 100%)}
  .caption{position:absolute;top:96px;left:60px;right:60px;text-align:center}
  h1{font-size:68px;line-height:1.35;font-weight:700;color:#e8b84b}
  p{margin-top:18px;font-size:36px;line-height:1.45;color:#d9cbe0}
  html[lang=km] h1{font-size:62px;line-height:1.6}
  html[lang=km] p{font-size:34px;line-height:1.7}
  .screen{position:absolute;left:50%;top:440px;transform:translateX(-50%);width:810px;height:1440px;
    border-radius:48px;overflow:hidden;border:6px solid #3d3147;box-shadow:0 30px 80px rgba(0,0,0,.55)}
  .screen img{width:100%;height:100%;display:block}
  </style></head><body>
  <div class="caption"><h1>${title}</h1><p>${subtitle}</p></div>
  <div class="screen"><img src="${dataUri(screenPng, 'image/png')}"></div>
  </body></html>`;
}

function featureGraphicHtml() {
  const stars = Array.from({ length: 40 }, (_, i) => {
    const x = (i * 97) % 1024, y = (i * 53) % 500, r = 1 + (i % 3) * 0.6, o = 0.25 + (i % 5) * 0.1;
    return `<circle cx="${x}" cy="${y}" r="${r}" fill="#e8b84b" opacity="${o}"/>`;
  }).join('');
  return `<html><head><style>${baseCss}
  body{width:1024px;height:500px;overflow:hidden;position:relative;
    background:linear-gradient(120deg,#120e16 0%,#1a1520 45%,#33243d 100%)}
  svg{position:absolute;inset:0}
  .icon{position:absolute;left:92px;top:110px;width:280px;height:280px;border-radius:64px;
    box-shadow:0 20px 60px rgba(0,0,0,.5)}
  .text{position:absolute;left:420px;top:96px;right:32px}
  .km{font-size:76px;font-weight:700;line-height:1.45;color:#e8b84b;white-space:nowrap}
  .en{font-size:46px;font-weight:700;line-height:1.2;margin-top:4px}
  .tag{margin-top:20px;font-size:25px;color:#d9cbe0;line-height:1.7}
  </style></head><body>
  <svg width="1024" height="500">${stars}</svg>
  <img class="icon" src="${dataUri(iconPng, 'image/png')}">
  <div class="text">
    <div class="km">ប្រតិទិនខ្មែរ</div>
    <div class="en">Khmer Calendar</div>
    <div class="tag">Lunar dates · Holidays · Sila days · Reminders<br>ចន្ទគតិ · ថ្ងៃបុណ្យ · ថ្ងៃសីល · ការរំលឹក</div>
  </div></body></html>`;
}

async function render(page, html, width, height, options) {
  await page.setViewportSize({ width, height });
  await page.setContent(html);
  await page.evaluate(async () => {
    await document.fonts.ready;
    await Promise.all([...document.images].map((img) => img.decode()));
  });
  await page.screenshot(options);
}

(async () => {
  const browser = await chromium.launch();
  const page = await browser.newPage({ deviceScaleFactor: 1 });
  fs.mkdirSync(path.join(outDir, 'screenshots'), { recursive: true });
  for (const [name, km, en] of screens) {
    for (const [lang, [title, subtitle]] of [['km', km], ['en', en]]) {
      const screenPng = path.join(shotsDir, `store_${lang}_${name}.png`);
      const target = path.join(outDir, 'screenshots', `${lang}-${name.replace(/_/g, '-')}.jpg`);
      await render(page, screenshotHtml(lang, screenPng, title, subtitle), 1080, 1920,
        { path: target, type: 'jpeg', quality: 92 });
      console.log(target);
    }
  }
  const feature = path.join(outDir, 'feature-graphic.png');
  await render(page, featureGraphicHtml(), 1024, 500, { path: feature });
  console.log(feature);
  await browser.close();
})();
