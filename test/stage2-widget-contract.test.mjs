import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const kt = rel => fs.readFileSync(path.join(ROOT, 'app/src/main/java/com/pickle/memowidget', rel), 'utf8');
const xml = rel => fs.readFileSync(path.join(ROOT, 'app/src/main/res/layout', rel), 'utf8');

function checkBalancedDelimiters(src, label) {
  let braces = 0, parens = 0, brackets = 0;
  let inStr = false, inChar = false, inLineComment = false, inBlockComment = false;
  for (let i = 0; i < src.length; i++) {
    const ch = src[i], next = src[i + 1];
    if (inLineComment) { if (ch === '\n') inLineComment = false; continue; }
    if (inBlockComment) { if (ch === '*' && next === '/') { inBlockComment = false; i++; } continue; }
    if (inStr) {
      if (ch === '\\') { i++; continue; }
      if (ch === '"') inStr = false;
      continue;
    }
    if (inChar) {
      if (ch === '\\') { i++; continue; }
      if (ch === '\'') inChar = false;
      continue;
    }
    if (ch === '/' && next === '/') { inLineComment = true; i++; continue; }
    if (ch === '/' && next === '*') { inBlockComment = true; i++; continue; }
    if (ch === '"') { inStr = true; continue; }
    if (ch === '\'') { inChar = true; continue; }
    if (ch === '{') braces++;
    else if (ch === '}') braces--;
    else if (ch === '(') parens++;
    else if (ch === ')') parens--;
    else if (ch === '[') brackets++;
    else if (ch === ']') brackets--;
    assert.ok(braces >= 0, `${label}: unmatched '}' near index ${i}`);
    assert.ok(parens >= 0, `${label}: unmatched ')' near index ${i}`);
    assert.ok(brackets >= 0, `${label}: unmatched ']' near index ${i}`);
  }
  assert.equal(braces, 0, `${label}: unbalanced braces (${braces})`);
  assert.equal(parens, 0, `${label}: unbalanced parens (${parens})`);
  assert.equal(brackets, 0, `${label}: unbalanced brackets (${brackets})`);
}

test('수정된 모든 Kotlin 파일 구문(괄호/중괄호/대괄호 균형) 검증', () => {
  const files = [
    'data/NotionClient.kt',
    'data/AccountVault.kt',
    'data/MemoRepository.kt',
    'model/MemoItem.kt',
    'MainActivity.kt',
    'MemoListActivity.kt',
    'WidgetConfigActivity.kt',
    'QuickInputActivity.kt',
    'widget/MemoWidgetProvider.kt',
  ];
  for (const f of files) {
    checkBalancedDelimiters(kt(f), f);
  }
});

test('NotionClient.kt 보안 이중 차단 가드 및 2025-09-03 WORK_DS 양방향 업서트/충돌 계약 검증', () => {
  const src = kt('data/NotionClient.kt');
  // 최상단 계정 카테고리 이중 차단 가드
  const guardRe = /if\s*\(memo\.category\s*==\s*AccountVault\.ACCOUNT_CATEGORY\)\s*return@withContext\s+Result\.failure\(SecurityException\("계정 카테고리는 노션 동기화 대상이 아닙니다\."\)\)/g;
  const matches = src.match(guardRe) || [];
  assert.ok(matches.length >= 3, 'createMemoPage, upsertMemoPage, pullMemoUpdate 모두 계정 이중 차단 가드 필수');

  // API 버전 및 WORK_DS ID
  assert.match(src, /NOTION_VERSION\s*=\s*"2025-09-03"/);
  assert.match(src, /DEFAULT_WORK_DATA_SOURCE_ID\s*=\s*"fd1c4b02-dbe6-44e8-a94d-1fc5686b45fc"/);

  // 계약서 1장 속성명 (' Task' 앞 공백 1칸 포함)
  assert.match(src, /PROP_TITLE\s*=\s*" Task"/);
  assert.match(src, /PROP_STATUS\s*=\s*"상태"/);
  assert.match(src, /PROP_FIELD\s*=\s*"분야"/);
  assert.match(src, /PROP_ASSIGNEE\s*=\s*"맡을 AI"/);
  assert.match(src, /PROP_SOURCE\s*=\s*"유입 출처"/);
  assert.match(src, /PROP_WIDGET_UUID\s*=\s*"위젯 UUID"/);
  assert.match(src, /PROP_TASK_TYPE\s*=\s*"작업 유형"/);

  // Upsert query + PATCH + POST + URL/Hash 중복 차단 + Pull conflict 감지
  assert.match(src, /\/v1\/data_sources\/\$dataSourceId\/query/);
  assert.match(src, /"PATCH",\s*"https:\/\/api\.notion\.com\/v1\/pages\/\$existingPageId"/);
  assert.match(src, /"POST",\s*"https:\/\/api\.notion\.com\/v1\/pages"/);
  assert.match(src, /queryPageByUrlOrHash/);
  assert.match(src, /last_edited_time/);
  assert.match(src, /hasConflict\s*=\s*true/);
  // 모호한 입력 안전 접수 (미니미 + 대기)
  assert.match(src, /"미니미"\s*to\s*true/);
  assert.match(src, /statuses\.add\("대기"\)/);
});

test('AccountVault.kt Android Keystore 마스터키 래핑 및 세션 잠금 복호화 거부 검증', () => {
  const src = kt('data/AccountVault.kt');
  assert.match(src, /AndroidKeyStore/);
  assert.match(src, /KeyGenParameterSpec\.Builder/);
  assert.match(src, /AES\/GCM\/NoPadding/);
  assert.match(src, /wrapDataKeyWithKeystore/);
  assert.match(src, /unwrapDataKeyWithKeystore/);
  assert.match(src, /remove\(KEY_LEGACY_PLAIN_DATA_KEY\)/);
  assert.match(src, /if\s*\(!isSessionUnlocked\)\s*\{\s*return\s+LOCKED_PLACEHOLDER/);
  assert.match(src, /migrateLegacyEncryptedText/);
  // 평문 데이터키 신규 저장 금지
  assert.doesNotMatch(src, /putString\(KEY_DATA_KEY/);
  assert.doesNotMatch(src, /putString\(KEY_LEGACY_PLAIN_DATA_KEY/);
});

test('백업 JSON 계정 카테고리 완전 제외, UI 편집 모드 토글, Sunset Sorbet 18종 아이콘 일관 적용 검증', () => {
  const mainSrc = kt('MainActivity.kt');
  const repoSrc = kt('data/MemoRepository.kt');
  const listSrc = kt('MemoListActivity.kt');
  const cfgSrc = kt('WidgetConfigActivity.kt');
  const provSrc = kt('widget/MemoWidgetProvider.kt');

  // 백업 JSON 계정 제외
  assert.match(repoSrc, /filter\s*\{\s*it\.category\s*!=\s*AccountVault\.ACCOUNT_CATEGORY\s*\}/);
  assert.match(mainSrc, /item\.optString\("category",\s*""\)\s*!=\s*AccountVault\.ACCOUNT_CATEGORY/);

  // UI 편집 모드 토글
  assert.match(mainSrc, /btn_dash_edit_ui/);
  assert.match(mainSrc, /toggleUiEditMode/);
  assert.match(xml('activity_main.xml'), /@\+id\/btn_dash_edit_ui/);

  // MemoListActivity / WidgetConfigActivity / MemoWidgetProvider 모두 CategoryProfile.iconResFor(key, themeMode) 일관 적용
  assert.match(listSrc, /CategoryProfile\.iconResFor\(headerIconKey,\s*tMode\)/);
  assert.match(xml('activity_memo_list.xml'), /@\+id\/img_list_header_icon/);

  assert.match(cfgSrc, /CategoryProfile\.iconResFor\(iconKey,\s*themeMode\)/);
  assert.match(xml('activity_widget_config.xml'), /@\+id\/preview_category_icon/);

  assert.match(provSrc, /CategoryProfile\.iconResFor\(iconKey,\s*themeMode\)/);
  assert.match(xml('widget_memo.xml'), /@\+id\/widget_category_icon/);
});

test('MemoItem.kt 2단계 계약 필드 및 하위 호환 직렬화 검증', () => {
  const src = kt('model/MemoItem.kt');
  for (const field of ['clientUuid', 'brand', 'taskType', 'source', 'notionLastEditedTime', 'hasConflict', 'contentHash']) {
    assert.match(src, new RegExp(`val\\s+${field}\\s*:`), `MemoItem missing field ${field}`);
    assert.match(src, new RegExp(`put\\("${field}"`), `MemoItem.toJson missing ${field}`);
  }
});

test('docs/index.html (iPhone PWA) JS 구문 검증 및 UUID·아이폰PWA·계정제외 규격 확인', () => {
  const html = fs.readFileSync(path.join(ROOT, 'docs/index.html'), 'utf8');
  const scriptMatch = html.match(/<script>([\s\S]*?)<\/script>/);
  assert.ok(scriptMatch, 'docs/index.html에 인라인 <script>가 있어야 합니다.');

  // 구문 에러가 있으면 SyntaxError 발생
  assert.doesNotThrow(() => new Function(scriptMatch[1]), 'docs/index.html JS 문법 오류 없음');

  const js = scriptMatch[1];
  assert.match(js, /NOTION_API_VERSION\s*=\s*'2025-09-03'/);
  assert.match(js, /WORK_DS_ID\s*=\s*'fd1c4b02-dbe6-44e8-a94d-1fc5686b45fc'/);
  assert.match(js, /PWA_SOURCE_LABEL\s*=\s*'아이폰PWA'/);
  assert.match(js, /function generateClientUuid\(\)/);
  assert.match(js, /'유입 출처':\s*\{\s*select:\s*\{\s*name:\s*memo\.source\s*\|\|\s*PWA_SOURCE_LABEL/);
  assert.match(js, /'위젯 UUID':/);
  assert.match(js, /' Task':/);
  assert.match(js, /if\s*\(isAccountMemo\(memo\)\)\s*return\s+null;/);
  assert.match(js, /const safeMemos\s*=\s*state\.memos\.filter\(m\s*=>\s*!isAccountMemo\(m\)\)/);
});
