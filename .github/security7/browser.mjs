import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { readFileSync, writeFileSync } from 'node:fs';
import { chromium } from 'playwright-core';
import { checkPolicy } from './chrome-policy.mjs';

const [base, db, phase, memberFile, spki, ...commands] = process.argv.slice(2);
const split = commands.indexOf('--source');
const active = split < 0 ? commands : commands.slice(0, split);
const [client, ...args] = active;
const { user, password } = JSON.parse(readFileSync(memberFile, 'utf8'));
const stages = ['previous', 'candidate', 'restored'];
const lifecycle = ['memoEdit', 'memoDelete', 'memoAbsent', 'memoRecovered'];
const overlap = ['overlapEdit', 'overlapDelete', 'overlapAbsent', 'overlapRecovered'];
assert.ok(stages.includes(phase) || lifecycle.includes(phase) || overlap.includes(phase));
const title = key => `운영회귀 ${db} ${key}`;
const body = key => `한글 메모 ${db} ${key} - 저장과 복원`;
const list = '/cop/smt/mtm/selectMemoTodoList.do';
const logout = 'a[onclick*="egovUnitContentLogoutForm"]';
const browser = await chromium.launch({ channel: 'chrome', args: [`--ignore-certificate-errors-spki-list=${spki}`] });
const context = await browser.newContext({ locale: 'ko-KR', viewport: { width: 1440, height: 900 } });
await context.route('**/*', route => route.request().url().startsWith(base + '/') ? route.continue() : route.abort());
const page = await context.newPage();
const writer = { page, user, logins: 0 };
if (overlap.includes(phase)) {
  assert.ok(split > 0);
  context.on('request', request => {
    if (request.method() === 'POST' && request.url() === base + '/uat/uia/actionLogin.do') writer.logins++;
  });
}
const errors = [];
const reloads = { _top: 0, _left: 0 };
page.on('framenavigated', frame => { if (Object.hasOwn(reloads, frame.name())) reloads[frame.name()]++; });
const dialogs = [];
let cancel = false;
function observe(tab) {
  tab.setDefaultTimeout(20000);
  tab.on('dialog', dialog => {
    const accept = dialog.type() === 'confirm' && !cancel;
    dialogs.push({ type: dialog.type(), message: dialog.message(), accept });
    return accept ? dialog.accept() : dialog.dismiss();
  });
  tab.on('pageerror', error => errors.push(error));
  return tab;
}
observe(page);
const screenshot = (name, tab = page) => tab.screenshot({ path: `target/ops/${phase}-${name}.png` });

async function visit(path, tab = page) {
  const response = await tab.goto(base + path);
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

function query(input) {
  return execFileSync(client, args, { input: input + '\n', encoding: 'utf8' }).trim();
}

async function detail(frame, key) {
  await frame.getByRole('link', { name: title(key), exact: true }).click();
  await frame.getByText(body(key), { exact: true }).waitFor();
  await frame.getByText(title(key), { exact: true }).waitFor();
  const id = await frame.locator('input[name=todoId]').inputValue();
  assert.match(id, /^[A-Za-z0-9_-]+$/);
  assert.equal(query(`SELECT COUNT(*) FROM COMTNMEMOTODO WHERE TODO_ID='${id}' AND TODO_SJ='${title(key)}'
    AND TODO_CN='${body(key)}' AND WRTER_ID='${user}';`), '1', key);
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
  const frameReloads = { top: reloads._top - before._top, left: reloads._left - before._left };
  assert.deepEqual(frameReloads, { top: 3, left: 3 });
  await screenshot('logout');
  return frameReloads;
}

const links = page.locator('.board_list tbody a');

async function search(key, found) {
  await page.locator('select[name=searchCnd]').selectOption('0');
  await page.locator('input[name=searchWrd]').fill(title(key));
  await page.locator('input.s_btn').click();
  if (found) await page.getByRole('link', { name: title(key), exact: true }).waitFor();
  else await page.locator('.board_list tbody td[colspan="5"]').waitFor();
  assert.equal(await links.count(), found ? 1 : 0);
}

async function register() {
  const expected = stages.slice(0, stages.indexOf(phase) + 1);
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
  await links.first().waitFor();
  assert.equal(await links.count(), expected.length);
  await screenshot('list');
  await search(phase, true);
  records[phase] = await detail(page, phase);
  assert.equal(new Set(Object.values(records)).size, expected.length);
  await screenshot('detail');
  return records;
}

async function editMemo(id) {
  assert.equal(await detail(page, 'candidate'), id);
  await page.locator('input[onclick*="fn_egov_update_memotodo"]').click();
  const date = await page.locator('#todoDe').inputValue();
  assert.match(date, /^\d{4}-\d\d-\d\d$/);
  await page.locator('#todoNm').fill(title('updated'));
  await page.locator('#todoCn').fill(body('updated'));
  await page.locator('#todoBeginHour').selectOption('13');
  await page.locator('#todoBeginMin').selectOption('15');
  await page.locator('#todoEndHour').selectOption('12');
  const save = page.locator('input.s_submit');
  await save.click();
  assert.equal(dialogs.at(-1)?.type, 'alert');
  assert.match(dialogs.at(-1).message, /할일종료시분/);
  assert.equal(query(`SELECT COUNT(*) FROM COMTNMEMOTODO WHERE TODO_ID='${id}' AND TODO_SJ='${title('candidate')}'
    AND TODO_CN='${body('candidate')}' AND TODO_BEGIN_TIME='${date}0900' AND TODO_END_TIME='${date}1000';`), '1');
  await page.locator('#todoEndHour').selectOption('14');
  await page.locator('#todoEndMin').selectOption('45');
  await save.click();
  await page.getByRole('link', { name: title('updated'), exact: true }).waitFor();
  assert.equal(dialogs.at(-1)?.accept, true);
  await search('candidate', false);
  await visit(list);
  return date;
}

async function changeMemo() {
  const { records } = JSON.parse(readFileSync('target/ops/restored.json', 'utf8'));
  const id = records.candidate;
  assert.match(id, /^[A-Za-z0-9_-]+$/);
  const date = phase === 'memoEdit' ? await editMemo(id)
    : JSON.parse(readFileSync('target/ops/memoEdit.json', 'utf8')).date;
  const remaining = {};
  if (phase !== 'memoAbsent') {
    await search('updated', true);
    assert.equal(await detail(page, 'updated'), id);
    const time = (await page.locator('.wTable tr').first().locator('td').innerText()).replace(/\s+/g, '');
    assert.equal(time, `${date}13:15~14:45`);
    const stored = `SELECT COUNT(*) FROM COMTNMEMOTODO WHERE TODO_ID='${id}' AND WRTER_ID='${user}'
      AND LAST_UPDUSR_ID='${user}' AND TODO_BEGIN_TIME='${date}1315' AND TODO_END_TIME='${date}1445';`;
    assert.equal(query(stored), '1');
    await screenshot('updated');
    if (phase === 'memoDelete') {
      const remove = page.locator('a[onclick*="fn_egov_delete_memotodo"]');
      cancel = true;
      await remove.click();
      cancel = false;
      assert.equal(dialogs.at(-1)?.type, 'confirm');
      assert.equal(dialogs.at(-1).accept, false);
      assert.equal(query(stored), '1');
      await remove.click();
      await page.locator('.board_list').waitFor();
      assert.equal(dialogs.at(-1)?.accept, true);
    } else {
      remaining.updated = id;
    }
    await visit(list);
  }
  if (!remaining.updated) {
    assert.equal(query(`SELECT COUNT(*) FROM COMTNMEMOTODO WHERE TODO_ID='${id}';`), '0');
    await search('updated', false);
    await screenshot('absent');
    await visit(list);
  }
  await checkSurvivors(remaining, records);
  return { records: remaining, date, dialogs };
}

async function checkSurvivors(remaining, records) {
  assert.equal(await links.count(), Object.keys(remaining).length + 2);
  await screenshot('list');
  for (const key of ['previous', 'restored']) {
    remaining[key] = await detail(page, key);
    assert.equal(remaining[key], records[key]);
    await visit(list);
  }
}

// 같은 작성자의 두 창에서 같은 버전을 연 다음, 제출 순서만 바꿉니다.
const intervals = {
  updated: ['13:15', '14:45'], firstA: ['10:05', '11:15'], firstB: ['12:20', '13:30'],
  secondB: ['14:35', '15:45'], secondA: ['16:10', '17:50'],
  parallelA: ['08:15', '09:05'], parallelB: ['18:05', '19:25'],
};

async function checkVersion(tab, key, id, date) {
  assert.equal(await detail(tab, key), id);
  const [start, end] = intervals[key];
  const displayed = await tab.locator('.wTable tr').first().locator('td').innerText();
  assert.equal(displayed.replace(/\s+/g, ''), `${date}${start}~${end}`);
  assert.equal(query(`SELECT COUNT(*) FROM COMTNMEMOTODO WHERE TODO_ID='${id}'
    AND TODO_BEGIN_TIME='${date}${start.replace(':', '')}' AND TODO_END_TIME='${date}${end.replace(':', '')}';`), '1');
}

async function prepareEdit(tab, from, next) {
  await tab.locator('input[onclick*="fn_egov_update_memotodo"]').click();
  assert.equal(await tab.locator('#todoNm').inputValue(), title(from));
  assert.equal(await tab.locator('#todoCn').inputValue(), body(from));
  await tab.locator('#todoNm').fill(title(next));
  await tab.locator('#todoCn').fill(body(next));
  for (const [field, time] of [['Begin', intervals[next][0]], ['End', intervals[next][1]]]) {
    const [hour, minute] = time.split(':');
    await tab.locator(`#todo${field}Hour`).selectOption(hour);
    await tab.locator(`#todo${field}Min`).selectOption(minute);
  }
}

async function submit(tab, action, expected) {
  const url = `${base}/cop/smt/mtm/${action}MemoTodo.do`;
  const button = action === 'update' ? 'input.s_submit' : 'a[onclick*="fn_egov_delete_memotodo"]';
  const [response] = await Promise.all([
    tab.waitForResponse(r => r.url() === url && r.request().method() === 'POST'),
    tab.locator(button).click(),
  ]);
  const status = response.status();
  if (expected === undefined) assert.ok(status === 200 || status === 409, `${action}: ${status}`);
  else assert.equal(status, expected, action);
  await tab.locator(status === 403 ? '.error p.title' : status === 409 ? '[role=alert]' : '.board_list').waitFor();
  return status;
}

async function checkConflict(tab, draft, date) {
  assert.match(await tab.locator('[role=alert]').innerText(), /요청을 반영하지 않았습니다/);
  if (draft) {
    const [start, end] = intervals[draft];
    const fields = await tab.locator('.wTable td').allInnerTexts();
    assert.deepEqual(fields, [`${date} ${start} ~ ${end}`, title(draft), body(draft)]);
  } else {
    assert.equal(await tab.locator('.wTable').count(), 0);
  }
  await screenshot(`conflict-${draft || 'delete'}`, tab);
}

async function overlappingMemos() {
  const { records, date } = JSON.parse(readFileSync('target/ops/memoRecovered.json', 'utf8'));
  const id = records.updated;
  assert.match(id, /^[A-Za-z0-9_-]+$/);
  const writes = [];
  const remaining = {};
  if (phase === 'overlapEdit') {
    const other = observe(await context.newPage());
    const tabs = { A: page, B: other };
    let current = 'updated';
    const version = () => Number(query(`SELECT TODO_VERSION FROM COMTNMEMOTODO WHERE TODO_ID='${id}';`));
    assert.equal(version(), 1);
    for (const [round, order] of [['first', 'AB'], ['second', 'BA'], ['parallel', 'AB']]) {
      const opened = current;
      const before = version();
      const edits = [...order].map(window => ({ window, tab: tabs[window],
        draft: round + window }));
      for (const { tab, draft } of edits) {
        await visit(list, tab);
        await checkVersion(tab, opened, id, date);
        await prepareEdit(tab, opened, draft);
        assert.equal(await tab.locator('[name=todoVersion]').inputValue(), String(before));
      }
      const statuses = round === 'parallel'
        ? await Promise.all(edits.map(({ tab }) => submit(tab, 'update')))
        : [await submit(edits[0].tab, 'update', 200), await submit(edits[1].tab, 'update', 409)];
      assert.deepEqual([...statuses].sort(), [200, 409]);
      const winner = edits[statuses.indexOf(200)];
      const rejected = edits[statuses.indexOf(409)];
      current = winner.draft;
      assert.equal(version(), before + 1);
      await checkVersion(winner.tab, current, id, date);
      await screenshot(current, winner.tab);
      await checkConflict(rejected.tab, rejected.draft, date);
      for (const [i, { window, draft }] of edits.entries()) {
        writes.push({ round, window, opened, draft, saved: current, status: statuses[i], version: before + 1 });
      }
      if (round === 'parallel') {
        // 충돌 화면에서 최신 내용을 다시 읽은 후에만 새 수정이 가능합니다.
        await rejected.tab.locator('input.s_submit').click();
        await rejected.tab.getByText(body(current), { exact: true }).waitFor();
        await prepareEdit(rejected.tab, current, 'secondA');
        const status = await submit(rejected.tab, 'update', 200);
        await checkVersion(rejected.tab, 'secondA', id, date);
        await screenshot('secondA', rejected.tab);
        assert.equal(version(), before + 2);
        writes.push({ action: 'reapply', opened: current, saved: 'secondA', status, version: version() });
        const denied = await submit(winner.tab, 'delete', 409);
        await checkConflict(winner.tab, null, date);
        assert.equal(version(), before + 2);
        await visit(list, winner.tab);
        await checkVersion(winner.tab, 'secondA', id, date);
        writes.push({ action: 'delete', opened: current, saved: 'secondA', status: denied, version: version() });
        current = 'secondA';
      }
    }
    remaining[current] = id;
  } else if (phase === 'overlapDelete') {
    const edit = observe(await context.newPage());
    const duplicate = observe(await context.newPage());
    for (const tab of [page, edit, duplicate]) {
      await visit(list, tab);
      await checkVersion(tab, 'secondA', id, date);
    }
    await prepareEdit(edit, 'secondA', 'firstB');
    for (const [tab, action, expected] of [[page, 'delete', 200], [edit, 'update', 403], [duplicate, 'delete', 403]]) {
      const status = await submit(tab, action, expected);
      assert.equal(query(`SELECT COUNT(*) FROM COMTNMEMOTODO WHERE TODO_ID='${id}';`), '0');
      writes.push({ action, status });
      await screenshot(`${action}-${status}`, tab);
    }
  } else if (phase === 'overlapRecovered') {
    await checkVersion(page, 'secondA', id, date);
    assert.equal(query(`SELECT TODO_VERSION FROM COMTNMEMOTODO WHERE TODO_ID='${id}';`), '5');
    remaining.secondA = id;
    await screenshot('restored');
  }
  await visit(list);
  if (!remaining.secondA) {
    assert.equal(query(`SELECT COUNT(*) FROM COMTNMEMOTODO WHERE TODO_ID='${id}';`), '0');
    await search('secondA', false);
    await screenshot('absent');
    await visit(list);
  }
  await checkSurvivors(remaining, records);
  return { records: remaining, date, writes, dialogs };
}

try {
  await visit('/uat/uia/egovLoginUsr.do');
  await login(page.mainFrame());
  await visit(list);
  const registration = stages.includes(phase);
  const result = registration ? { records: await register() }
    : lifecycle.includes(phase) ? await changeMemo() : await overlappingMemos();
  if (overlap.includes(phase)) {
    // 작성자의 기존 모든 창을 유지한 채 다른 회원과 관리자는 별도 환경에서 로그인합니다.
    await checkPolicy({ browser, base, db, phase, active, source: commands.slice(split + 1), writer, records: result.records });
  }
  await visit('/EgovContent.do');
  await page.locator(logout).click();
  await page.locator('#loginForm').waitFor();
  await page.waitForLoadState('load');
  if (registration) result.frameReloads = await checkFrames();
  if (errors.length) throw errors[0];
  const report = { db, phase, chrome: browser.version(), ...result, pageErrors: errors.length };
  writeFileSync(`target/ops/${phase}.json`, JSON.stringify(report) + '\n');
  console.log('Chrome:', JSON.stringify(report));
} finally {
  await browser.close();
}
