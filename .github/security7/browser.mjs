import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { readFileSync, writeFileSync } from 'node:fs';
import { chromium } from 'playwright-core';

const [base, db, phase, memberFile, spki, client, ...args] = process.argv.slice(2);
const { user, password } = JSON.parse(readFileSync(memberFile, 'utf8'));
const stages = ['previous', 'candidate', 'restored'];
assert.ok(stages.includes(phase));
const expected = stages.slice(0, stages.indexOf(phase) + 1);
const title = key => `운영회귀 ${db} ${key}`;
const body = key => `한글 메모 ${db} ${key} - 저장과 복원`;
const list = '/cop/smt/mtm/selectMemoTodoList.do';
const logout = 'a[onclick*="egovUnitContentLogoutForm"]';
const browser = await chromium.launch({ channel: 'chrome', args: [`--ignore-certificate-errors-spki-list=${spki}`] });
const context = await browser.newContext({ locale: 'ko-KR', viewport: { width: 1440, height: 900 } });
await context.route('**/*', route => route.request().url().startsWith(base + '/') ? route.continue() : route.abort());
const page = await context.newPage();
page.setDefaultTimeout(20000);
const errors = [];
const reloads = { _top: 0, _left: 0 };
page.on('framenavigated', frame => { if (Object.hasOwn(reloads, frame.name())) reloads[frame.name()]++; });
page.on('dialog', dialog => dialog.type() === 'confirm' ? dialog.accept() : dialog.dismiss());
page.on('pageerror', error => errors.push(error));
const screenshot = name => page.screenshot({ path: `target/ops/${phase}-${name}.png` });

async function visit(path) {
  const response = await page.goto(base + path);
  assert.equal(response.status(), 200, path);
}

async function login(frame) {
  await frame.locator('#typeGnr').click();
  await frame.locator('#id').fill(user);
  await frame.locator('#password').fill(password);
  await frame.locator('.btn_login:visible').first().click();
  await frame.locator(logout).waitFor();
  assert.ok((await frame.locator('body').innerText()).includes(`${user}(${user})`));
}

async function detail(frame, key) {
  await frame.getByRole('link', { name: title(key), exact: true }).click();
  await frame.getByText(body(key), { exact: true }).waitFor();
  await frame.getByText(title(key), { exact: true }).waitFor();
  const id = await frame.locator('input[name=todoId]').inputValue();
  assert.match(id, /^[A-Za-z0-9_-]+$/);
  const input = `SELECT COUNT(*) FROM COMTNMEMOTODO WHERE TODO_ID='${id}' AND TODO_SJ='${title(key)}' AND TODO_CN='${body(key)}' AND WRTER_ID='${user}';\n`;
  assert.equal(execFileSync(client, args, { input, encoding: 'utf8' }).trim(), '1', key);
  return id;
}

async function checkFrames() {
  await visit('/index.do');
  await login(page.frame({ name: '_content' }) || page.mainFrame());
  if (!page.frame({ name: '_content' })) await visit('/index.do');
  const content = page.frame({ name: '_content' });
  const top = page.frame({ name: '_top' });
  const left = page.frame({ name: '_left' });
  const topLogout = top.locator('a[onclick*="logout()"]');
  await topLogout.waitFor();
  await left.locator('a[href*="selectMemoTodoList.do"]').click();
  await detail(content, 'previous');
  await screenshot('menu');
  const before = { ...reloads };
  await topLogout.click();
  await content.locator('#loginForm').waitFor();
  await top.locator('#leftTimeInfo').waitFor({ state: 'detached' });
  await page.waitForLoadState('networkidle');
  for (const key of Object.keys(before)) assert.equal(reloads[key] - before[key], 1, key);
  await login(content);
  await topLogout.waitFor();
  await page.waitForLoadState('networkidle');
  await content.locator(logout).click();
  await content.locator('#loginForm').waitFor();
  await top.locator('#leftTimeInfo').waitFor({ state: 'detached' });
  await page.waitForLoadState('networkidle');
  for (const key of Object.keys(before)) assert.equal(reloads[key] - before[key], 3, key);
  await screenshot('logout');
}

try {
  await visit('/uat/uia/egovLoginUsr.do');
  await login(page.mainFrame());
  await visit(list);
  const records = {};
  for (const key of expected.slice(0, -1)) {
    records[key] = await detail(page, key);
    await visit(list);
  }
  await page.locator('a[onclick*="fn_egov_insert_memotodo"]').click();
  await page.locator('.ui-datepicker-trigger').click();
  await page.locator('.ui-datepicker-today a').click();
  assert.match(await page.locator('#todoDe').inputValue(), /^\d{4}-\d\d-\d\d$/);
  await page.locator('#todoNm').fill(title(phase));
  await page.locator('#todoCn').fill(body(phase));
  await page.locator('#todoBeginHour').selectOption({ index: 9 });
  await page.locator('#todoEndHour').selectOption({ index: 10 });
  await page.locator('input.s_submit').click();
  const links = page.locator('.board_list tbody a');
  await links.first().waitFor();
  assert.equal(await links.count(), expected.length);
  await screenshot('list');
  await page.locator('select[name=searchCnd]').selectOption('0');
  await page.locator('input[name=searchWrd]').fill(title(phase));
  await page.locator('input.s_btn').click();
  await links.first().waitFor();
  assert.equal(await links.count(), 1);
  records[phase] = await detail(page, phase);
  assert.equal(new Set(Object.values(records)).size, expected.length);
  await screenshot('detail');
  await visit('/EgovContent.do');
  await page.locator(logout).click();
  await page.locator('#loginForm').waitFor();
  if (phase === 'candidate') await checkFrames();
  // 이전판의 단독 로그인 JSP는 없는 상단 프레임을 참조합니다(공식 #1419).
  for (const error of errors) {
    if (phase === 'candidate' || !error.stack?.includes('egovLoginUsr.do') ||
        !error.message.includes("reading 'location'")) throw error;
  }
  const report = { db, phase, chrome: browser.version(), records, legacyLoginErrors: errors.length };
  writeFileSync(`target/ops/${phase}.json`, JSON.stringify(report) + '\n');
  console.log('Chrome:', JSON.stringify(report));
} finally {
  await browser.close();
}
