import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { mkdirSync, readFileSync, realpathSync, writeFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { chromium } from 'playwright-core';
import { checkAttachments } from './attachments.mjs';

export async function checkPolicy({ browser, base, db, phase, active, source, member, writer, records }) {
  const accounts = JSON.parse(readFileSync(0, 'utf8'));
  const memo = Boolean(records);
  if (member) accounts[2] = member;
  if (writer) accounts.pop();
  const restored = phase === 'restored';
  assert.equal(Boolean(source), restored || memo);
  const login = '/uat/uia/egovLoginUsr.do';
  const content = '/EgovContent.do';
  const main = '/uat/uia/actionMain.do';
  const adminList = '/sec/ram/EgovAuthorList.do';
  const roleList = '/sec/ram/EgovAuthorRoleList.do';
  const logout = 'a[onclick*="egovUnitContentLogoutForm"]';
  const out = phase === 'candidate' ? 'target/chrome' : `target/chrome/${phase}`;
  mkdirSync(out, { recursive: true });
  const errors = [];

  function roles([client, ...args]) {
    const input = "SELECT AUTHOR_CODE FROM COMTNAUTHORROLERELATE WHERE ROLE_CODE='ci-main' ORDER BY AUTHOR_CODE;\n";
    return execFileSync(client, args, { input, encoding: 'utf8' }).trim().split(/\r?\n/);
  }

  async function visit(page, path, expected) {
    const response = await page.goto(base + path);
    assert.equal(response.url(), base + path);
    assert.equal(response.status(), expected, path);
    return response.status();
  }

  async function identity({ page, user }) {
    await page.locator(logout).waitFor();
    assert.ok((await page.locator('body').innerText()).includes(`${user}(${user})`), user);
  }

  async function signIn({ user, password }) {
    const context = await browser.newContext({ locale: 'ko-KR', viewport: { width: 1440, height: 900 } });
    // 외부 요청을 차단하고 매 단계에서 캐시 대신 서버 응답을 확인합니다.
    await context.route('**/*', route => route.request().url().startsWith(base + '/') ? route.continue() : route.abort());
    const page = await context.newPage();
    page.setDefaultTimeout(20000);
    const session = { page, user, logins: 0 };
    page.on('pageerror', error => errors.push(error));
    page.on('request', request => {
      if (request.method() === 'POST' && request.url() === base + '/uat/uia/actionLogin.do') session.logins++;
    });
    await visit(page, login, 200);
    await page.locator('#typeGnr').click();
    await page.locator('#id').fill(user);
    await page.locator('#password').fill(password);
    await page.locator('.btn_login:visible').first().click();
    await identity(session);
    return session;
  }

  async function roleRow(page) {
    assert.equal(new URL(page.url()).pathname, roleList);
    assert.equal(await page.locator('input[name=authorCode]').inputValue(), 'ROLE_USER');
    const row = page.locator('tbody tr').filter({ has: page.getByRole('cell', { name: 'ci-main', exact: true }) });
    // 전체 DML의 롤과 검증용 롤이 두 쪽에 나뉘며 DB마다 반환 순서가 다릅니다.
    if (!await row.count()) await page.locator('.pagination').getByRole('link', { name: '2', exact: true }).click();
    await row.waitFor();
    return row;
  }

  async function save(page, row, flag) {
    await row.locator('input[name=delYn]').check();
    await row.locator('select[name=regYn]').selectOption(flag);
    page.once('dialog', dialog => dialog.type() === 'confirm' ? dialog.accept() : dialog.dismiss());
    const [response, refreshed] = await Promise.all([
      page.waitForResponse(r => r.request().method() === 'POST' && r.url() === base + '/sec/ram/EgovAuthorRoleInsert.do'),
      page.waitForResponse(r => r.request().method() === 'GET' && new URL(r.url()).pathname === roleList),
      page.locator('input[onclick*="fncAddAuthorRoleInsert"]').click(),
    ]);
    assert.equal(response.status(), 302);
    assert.equal(refreshed.status(), 200);
    assert.equal(new URL(refreshed.url()).searchParams.get('searchKeyword'), 'ROLE_USER');
  }

  const memoList = '/cop/smt/mtm/selectMemoTodoList.do';
  const memoTitle = key => `운영회귀 ${db} ${key}`;

  async function checkMemoList(page, keys, label) {
    await visit(page, memoList, 200);
    const table = page.locator('.board_list');
    const titles = await table.locator('tbody a').allInnerTexts();
    assert.deepEqual(titles.sort(), keys.map(memoTitle).sort(), label);
    if (!keys.length) await table.locator('tbody td[colspan="5"]').waitFor();
    await table.screenshot({ path: `${out}/${label}.png` });
    return titles.length;
  }

  // 다른 회원이 로그아웃한 후에도 작성자 세션에서 메모 본문과 원래 ID를 다시 확인합니다.
  async function readMemos(page, records) {
    const observed = {};
    for (const key of Object.keys(records)) {
      if (page.url() !== base + memoList) await visit(page, memoList, 200);
      await page.getByRole('link', { name: memoTitle(key), exact: true }).click();
      await page.getByText(`한글 메모 ${db} ${key} - 저장과 복원`, { exact: true }).waitFor();
      observed[key] = await page.locator('input[name=todoId]').inputValue();
    }
    assert.deepEqual(observed, records);
    return observed;
  }

  async function checkMember(member, status) {
    const { page } = member;
    const access = await visit(page, main, status);
    if (access === 200) await identity(member);
    const admin = await visit(page, adminList, 403);
    await visit(page, content, 200);
    await identity(member);
    return { access, admin };
  }

  async function verifyPolicy() {
    const [admin, first, second = writer] = await Promise.all(accounts.map(signIn));
    const otherWindows = writer ? writer.page.context().pages()
      .filter(page => page !== writer.page).map(page => ({ page, user: writer.user })) : [];
    if (writer) assert.equal(otherWindows.length, phase === 'overlapEdit' ? 1 : phase === 'overlapDelete' ? 2 : 0);
    const writerWindows = otherWindows.length ? [] : undefined;
    const memoVisibility = memo ? {} : undefined;
    await visit(admin.page, adminList, 200);
    await admin.page.locator('tr').filter({ has: admin.page.getByText('ROLE_USER', { exact: true }) })
      .locator('a[onclick*="fncSelectAuthorRole"]').click();
    const stages = [];
    for (const [stage, expected] of [['before', 403], ['granted', 200], ['revoked', 403]]) {
      const row = await roleRow(admin.page);
      const flag = await row.locator('select[name=regYn]').inputValue();
      const assigned = roles(active);
      const original = source ? roles(source) : undefined;
      assert.equal(flag, expected === 200 ? 'Y' : 'N');
      assert.deepEqual(assigned, flag === 'Y' ? ['ROLE_ADMIN', 'ROLE_USER'] : ['ROLE_ADMIN']);
      if (source) assert.deepEqual(original, ['ROLE_ADMIN'], `source DB: ${stage}`);
      await row.screenshot({ path: `${out}/${stage}.png` });
      const members = await Promise.all([first, second].map(member => checkMember(member, expected)));
      stages.push({ stage, flag, assigned, original, members });
      if (memo) {
        const [other, writer] = await Promise.all([
          checkMemoList(first.page, [], `${stage}-other`),
          checkMemoList(second.page, Object.keys(records), `${stage}-writer`),
        ]);
        memoVisibility[stage] = { other, writer };
      }
      if (writerWindows) writerWindows.push(await checkWindows(stage, expected));
      if (stage !== 'revoked') await save(admin.page, row, stage === 'before' ? 'Y' : 'N');
    }
    // 충돌 직후에도 보조 창에서 권한과 메모 목록을 서버에 다시 요청합니다.
    async function checkWindows(stage, status) {
      const results = [];
      for (const [index, member] of otherWindows.entries()) {
        const checks = await checkMember(member, status);
        const count = await checkMemoList(member.page, Object.keys(records), `${stage}-peer-${index + 1}`);
        results.push({ ...checks, count });
      }
      return { stage, results };
    }
    if (memo) await visit(first.page, content, 200);
    await first.page.locator(logout).click();
    await first.page.locator('#loginForm').waitFor();
    const denied = await first.page.goto(base + adminList);
    assert.equal(denied.url(), base + login);
    assert.equal((await denied.request().redirectedFrom().response()).status(), 302);
    await first.page.locator('#loginForm').waitFor();
    await checkMember(second, 403);
    if (writerWindows) writerWindows.push(await checkWindows('afterLogout', 403));
    let attachments, memoRecords;
    if (memo) {
      await checkMemoList(second.page, Object.keys(records), 'writer-after-logout');
      memoRecords = await readMemos(second.page, records);
      await visit(second.page, content, 200);
      await identity(second);
    } else {
      attachments = await checkAttachments(admin.page, base, out, phase);
    }
    await visit(admin.page, adminList, 200);
    await first.page.screenshot({ path: `${out}/logged-out.png` });
    await second.page.screenshot({ path: `${out}/still-signed-in.png` });
    const logins = [admin, first, second].map(session => session.logins);
    assert.deepEqual(logins, [1, 1, 1]);
    if (errors.length) throw errors[0];
    const report = { db, phase, chrome: browser.version(), stages, logins, attachments, memoRecords, memoVisibility, writerWindows, pageErrors: errors.length, afterLogout: {
      first: new URL(denied.url()).pathname, second: second.user, admin: new URL(admin.page.url()).pathname,
    } };
    return report;
  }

  let report;
  if (phase !== 'candidate' && !restored && !memo) {
    const admin = await signIn(accounts[0]);
    const attachments = await checkAttachments(admin.page, base, out, phase);
    await visit(admin.page, adminList, 200);
    assert.equal(admin.logins, 1);
    if (errors.length) throw errors[0];
    report = { db, phase, chrome: browser.version(), attachments, pageErrors: errors.length };
  } else {
    report = await verifyPolicy();
  }
  writeFileSync(`${out}/policy.json`, JSON.stringify(report) + '\n');
  console.log('Chrome policy:', JSON.stringify(report));
}

if (realpathSync(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const [base, db, spki, phase, ...commands] = process.argv.slice(2);
  const memo = ['memoEdit', 'memoDelete', 'memoAbsent', 'memoRecovered'].includes(phase);
  assert.ok(memo || ['candidate', 'edited', 'restored', 'removed', 'recovered', 'postclean', 'fallback', 'rewound'].includes(phase));
  const member = memo ? JSON.parse(readFileSync(commands.shift(), 'utf8')) : undefined;
  let records;
  if (memo) {
    const result = JSON.parse(readFileSync(`target/ops/${phase}.json`, 'utf8'));
    assert.equal(result.db, db);
    assert.equal(result.phase, phase);
    const keys = ['previous', 'restored'];
    if (phase === 'memoEdit' || phase === 'memoRecovered') keys.push('updated');
    assert.deepEqual(Object.keys(result.records).sort(), keys);
    records = result.records;
  }
  const split = commands.indexOf('--source');
  const active = split < 0 ? commands : commands.slice(0, split);
  const source = split < 0 ? null : commands.slice(split + 1);
  const browser = await chromium.launch({ channel: 'chrome', args: [`--ignore-certificate-errors-spki-list=${spki}`] });
  try {
    await checkPolicy({ browser, base, db, phase, active, source, member, records });
  } finally {
    await browser.close();
  }
}
