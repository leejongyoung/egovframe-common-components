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

const title = key => `첨부 복구 ${key}`;
const faq = '/uss/olh/faq/';
const sha = data => createHash('sha256').update(data).digest('hex');

function files(key) {
  const tint = key === 'candidate' ? 60 : 180;
  return [
    { name: `한글원본-${key}.png`, mimeType: 'image/png', buffer: png(32, 24, [tint, 120, 240]) },
    { name: `대용량-${key}.png`, mimeType: 'image/png', buffer: png(640, 560, [20, tint, 40]) },
  ];
}

async function detail(page, base, out, key, expected) {
  await page.goto(base + faq + 'selectFaqList.do');
  await page.locator('input[name=searchWrd]').fill(title(key));
  await page.locator('input.s_btn').click();
  await page.getByRole('link', { name: title(key), exact: true }).click();
  await page.getByText(`복구 답변 ${key}`, { exact: true }).waitFor();
  const links = page.locator('#egov_file_view_table a');
  assert.equal(await links.count(), expected.length);
  await page.screenshot({ path: `${out}/faq-${key}.png`, fullPage: true });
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

export async function checkAttachments(page, base, out, phase) {
  const downloads = {};
  if (phase === 'restored') {
    downloads.candidate = await detail(page, base, out, 'candidate', files('candidate'));
  }
  await page.goto(base + faq + 'selectFaqList.do');
  await page.locator('a[onclick*="insertFaqView.do"]').click();
  await page.waitForURL(base + faq + 'insertFaqView.do', { waitUntil: 'load' });
  await page.locator('#qestnSj').fill(title(phase));
  await page.locator('#qestnCn').fill(`복구 질문 ${phase}`);
  await page.locator('#answerCn').fill(`복구 답변 ${phase}`);
  const upload = files(phase);
  await page.locator('#egovComFileUploader').setInputFiles(upload);
  // onchange가 선택 목록을 다 그린 뒤에만 등록하고, 유효성 경고를 확인창으로 처리하지 않습니다.
  const selected = page.locator('#egovComFileList span');
  await selected.nth(upload.length - 1).waitFor();
  assert.deepEqual(await selected.allTextContents(), upload.map(file => file.name));
  const [response] = await Promise.all([
    page.waitForResponse(r => r.url() === base + faq + 'insertFaq.do' && r.request().method() === 'POST'),
    page.waitForEvent('dialog').then(async dialog => {
      if (dialog.type() !== 'confirm') {
        await dialog.dismiss();
        assert.fail(`FAQ ${phase}: ${dialog.message()}`);
      }
      await dialog.accept();
    }),
    page.locator('input.s_submit').click(),
  ]);
  assert.equal(response.status(), 200, 'FAQ 등록');
  assert.match(response.request().headers()['content-type'], /^multipart\/form-data;/);
  await page.locator('form[name=faqForm] input[name=searchWrd]').waitFor();
  downloads[phase] = await detail(page, base, out, phase, upload);
  console.log('FAQ attachments:', phase, JSON.stringify(downloads));
  return downloads;
}
