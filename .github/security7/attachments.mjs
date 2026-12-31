import assert from 'node:assert/strict';
import { createHash } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { crc32, deflateSync } from 'node:zlib';

// 빈 확장자 샘플 대신 작은 PNG와 1 MiB 임계값을 넘는 무압축 RGB PNG를 만듭니다.
function png(width, height, color) {
  function chunk(type, data) {
    const block = Buffer.alloc(data.length + 12);
    block.writeUInt32BE(data.length);
    block.write(type, 4);
    data.copy(block, 8);
    block.writeUInt32BE(crc32(block.subarray(4, -4)), block.length - 4);
    return block;
  }
  const header = Buffer.alloc(13);
  header.writeUInt32BE(width);
  header.writeUInt32BE(height, 4);
  header[8] = 8;
  header[9] = 2;
  const row = Buffer.alloc(1 + width * 3);
  row.fill(Buffer.from(color), 1);
  const pixels = Buffer.alloc(row.length * height, row);
  return Buffer.concat([Buffer.from('89504e470d0a1a0a', 'hex'), chunk('IHDR', header),
    chunk('IDAT', deflateSync(pixels, { level: 0 })), chunk('IEND', Buffer.alloc(0))]);
}

const title = key => `첨부 복구 ${key === 'recreated' ? 'candidate' : key}`;
const faq = '/uss/olh/faq/';
const sha = data => createHash('sha256').update(data).digest('hex');

function files(key) {
  const tint = { candidate: 60, restored: 180, recreated: 220 }[key];
  return [
    { name: `한글원본-${key}.png`, mimeType: 'image/png', buffer: png(32, 24, [tint, 120, 240]) },
    { name: `대용량-${key}.png`, mimeType: 'image/png', buffer: png(640, 560, [20, tint, 40]) },
  ];
}

const revised = { name: '수정본-candidate.png', mimeType: 'image/png', buffer: png(64, 48, [70, 40, 180]) };
const updatedAnswer = '첨부 변경을 반영한 답변';

async function search(page, base, key) {
  const list = base + faq + 'selectFaqList.do';
  await page.goto(list);
  await page.locator('input[name=searchWrd]').fill(title(key));
  const [response] = await Promise.all([
    page.waitForResponse(r => r.url() === list && r.request().method() === 'POST'),
    page.locator('input.s_btn').click(),
  ]);
  assert.equal(response.status(), 200);
  await page.waitForLoadState('load');
  assert.equal(await page.locator('input[name=searchWrd]').inputValue(), title(key));
}

async function detail(page, base, out, key, expected, checkpoint, answer = `복구 답변 ${key}`) {
  await search(page, base, key);
  await page.getByRole('link', { name: title(key), exact: true }).click();
  await page.getByText(answer, { exact: true }).waitFor();
  const links = page.locator('#egov_file_view_table a');
  assert.equal(await links.count(), expected.length);
  await page.screenshot({ path: `${out}/faq-${checkpoint}.png`, fullPage: true });
  const results = [];
  for (const { name, buffer } of expected) {
    const link = links.filter({ hasText: name });
    assert.ok((await link.innerText()).replace(/\s+/g, ' ').includes(`[${buffer.length} byte]`), name);
    const [download] = await Promise.all([page.waitForEvent('download'), link.click()]);
    assert.equal(new URL(download.url()).pathname, '/cmm/fms/FileDown.do');
    assert.equal(download.suggestedFilename().normalize('NFC'), name);
    const bytes = readFileSync(await download.path());
    assert.equal(bytes.length, buffer.length);
    const sha256 = sha(bytes);
    assert.equal(sha256, sha(buffer), name);
    results.push({ name, size: bytes.length, sha256 });
  }
  return results;
}

async function confirmAction(page, base, action, button) {
  const [response] = await Promise.all([
    page.waitForResponse(r => r.url() === base + faq + action && r.request().method() === 'POST'),
    page.waitForEvent('dialog').then(async dialog => {
      if (dialog.type() !== 'confirm') {
        await dialog.dismiss();
        assert.fail(`FAQ ${action}: ${dialog.message()}`);
      }
      await dialog.accept();
    }),
    button.click(),
  ]);
  assert.equal(response.status(), 200, action);
  await page.locator('form[name=faqForm] input[name=searchWrd]').waitFor();
  return response;
}

async function uploadFiles(page, base, action, upload) {
  await page.locator('#egovComFileUploader').setInputFiles(upload);
  // onchange가 선택 목록을 다 그린 뒤에만 등록하고, 유효성 경고를 확인창으로 처리하지 않습니다.
  const selected = page.locator('#egovComFileList span');
  await selected.nth(upload.length - 1).waitFor();
  assert.deepEqual(await selected.allTextContents(), upload.map(file => file.name));
  const response = await confirmAction(page, base, action, page.locator('input.s_submit'));
  assert.match(response.request().headers()['content-type'], /^multipart\/form-data;/);
}

async function edit(page, base, count) {
  await page.locator('form[name=faqForm] input.s_submit').click();
  await page.waitForURL(base + faq + 'updateFaqView.do', { waitUntil: 'load' });
  assert.equal(await page.locator('#qestnSj').inputValue(), title('candidate'));
  assert.equal(await page.locator('#egov_file_view_table img').count(), count);
}

export async function checkAttachments(page, base, out, phase) {
  const downloads = {};
  if (phase === 'postclean' || phase === 'fallback') {
    for (const key of ['restored', 'recreated']) {
      downloads[key] = await detail(page, base, out, key, files(key), key);
    }
    return downloads;
  }
  const original = files('candidate');
  const updated = [...original, revised];
  const remaining = updated.slice(1);
  if (phase === 'edited') {
    // 첫 복원본에서 신규 첨부까지 내려받은 뒤 기존 소형 파일만 삭제합니다.
    downloads.updated = await detail(page, base, out, 'candidate', updated, 'reopened', updatedAnswer);
    await edit(page, base, updated.length);
    const row = page.locator('#egov_file_view_table tr').filter({ hasText: original[0].name });
    const [deleted] = await Promise.all([
      page.waitForResponse(r => r.url() === base + '/cmm/fms/deleteFileInfs.do' && r.request().method() === 'POST'),
      row.locator('img').click(),
    ]);
    assert.equal(deleted.status(), 200, '개별 파일 삭제');
    await row.waitFor({ state: 'detached' });
    // 수정 화면은 응답 전에 행을 숨기므로 새 상세 페이지에서 다시 확인합니다.
    downloads.candidate = await detail(page, base, out, 'candidate', remaining, 'deleted', updatedAnswer);
    return downloads;
  }
  if (['restored', 'removed', 'rewound'].includes(phase)) {
    downloads.candidate = await detail(page, base, out, 'candidate', remaining, 'recovered', updatedAnswer);
  }
  if (phase === 'rewound') {
    downloads.restored = await detail(page, base, out, 'restored', files('restored'), 'survivor');
    return downloads;
  }
  if (phase === 'removed' || phase === 'recovered') {
    if (phase === 'removed') {
      await confirmAction(page, base, 'deleteFaq.do', page.locator('a[onclick*="fn_egov_delete_faq"]'));
    }
    await search(page, base, 'candidate');
    await page.locator('.board_list tbody td[colspan="4"]').waitFor();
    assert.equal(await page.locator('.board_list tbody a').count(), 0);
    await page.screenshot({ path: `${out}/faq-absent.png`, fullPage: true });
    downloads.restored = await detail(page, base, out, 'restored', files('restored'), 'survivor');
    if (phase === 'removed') return downloads;
    // 같은 제목으로 재등록해도 비활성 첨부가 새 글에 섞이면 안 됩니다.
    phase = 'recreated';
  }
  await page.goto(base + faq + 'selectFaqList.do');
  await page.locator('a[onclick*="insertFaqView.do"]').click();
  await page.waitForURL(base + faq + 'insertFaqView.do', { waitUntil: 'load' });
  await page.locator('#qestnSj').fill(title(phase));
  await page.locator('#qestnCn').fill(`복구 질문 ${phase}`);
  await page.locator('#answerCn').fill(`복구 답변 ${phase}`);
  const upload = phase === 'candidate' ? original : files(phase);
  await uploadFiles(page, base, 'insertFaq.do', upload);
  downloads[phase] = await detail(page, base, out, phase, upload, phase);
  if (phase === 'candidate') {
    await edit(page, base, original.length);
    await page.locator('#answerCn').fill(updatedAnswer);
    await uploadFiles(page, base, 'updateFaq.do', [revised]);
    downloads.updated = await detail(page, base, out, 'candidate', updated, 'updated', updatedAnswer);
  }
  return downloads;
}
