import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const kt = rel => fs.readFileSync(path.join(ROOT, 'app/src/main/java/com/pickle/memowidget', rel), 'utf8');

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
    'MemoDetailActivity.kt',
    'data/AttachmentFiles.kt',
    'ui/AttachmentActions.kt',
    'widget/MemoWidgetProvider.kt',
    'widget/MemoWidgetService.kt',
  ];
  for (const f of files) {
    checkBalancedDelimiters(kt(f), f);
  }
});

test('NotionClient.kt 보안 이중 차단 가드 및 2025-09-03 WORK_DS 양방향 업서트/충돌 계약 검증', () => {
  const src = kt('data/NotionClient.kt');
  const guardRe = /if\s*\(memo\.category\s*==\s*AccountVault\.ACCOUNT_CATEGORY\)\s*return@withContext\s+Result\.failure\(SecurityException\("계정 카테고리는 노션 동기화 대상이 아닙니다\."\)\)/g;
  const matches = src.match(guardRe) || [];
  assert.ok(matches.length >= 3, 'createMemoPage, upsertMemoPage, pullMemoUpdate 모두 계정 이중 차단 가드 필수');

  assert.match(src, /NOTION_VERSION\s*=\s*"2025-09-03"/);
  assert.match(src, /DEFAULT_WORK_DATA_SOURCE_ID\s*=\s*"fd1c4b02-dbe6-44e8-a94d-1fc5686b45fc"/);
  assert.match(src, /PROP_TITLE\s*=\s*" Task"/);
  assert.match(src, /PROP_STATUS\s*=\s*"상태"/);
  assert.match(src, /PROP_FIELD\s*=\s*"분야"/);
  assert.match(src, /PROP_ASSIGNEE\s*=\s*"맡을 AI"/);
  assert.match(src, /PROP_SOURCE\s*=\s*"유입 출처"/);
  assert.match(src, /PROP_WIDGET_UUID\s*=\s*"위젯 UUID"/);
  assert.match(src, /PROP_TASK_TYPE\s*=\s*"작업 유형"/);
  assert.match(src, /\/v1\/data_sources\/\$dataSourceId\/query/);
  assert.match(src, /hasConflict\s*=\s*true/);
});

test('AccountVault.kt Android Keystore 마스터키 래핑 및 세션 잠금 복호화 거부 검증', () => {
  const src = kt('data/AccountVault.kt');
  assert.match(src, /AndroidKeyStore/);
  assert.match(src, /KeyGenParameterSpec\.Builder/);
  assert.match(src, /AES\/GCM\/NoPadding/);
  assert.match(src, /wrapDataKeyWithKeystore/);
  assert.match(src, /unwrapDataKeyWithKeystore/);
  assert.match(src, /if\s*\(!isSessionUnlocked\)\s*\{\s*return\s+LOCKED_PLACEHOLDER/);
  assert.doesNotMatch(src, /putString\(KEY_DATA_KEY/);
});

test('백업 JSON 계정 카테고리 완전 제외 및 UI 파일 100% 원복 검증', () => {
  const mainSrc = kt('MainActivity.kt');
  const repoSrc = kt('data/MemoRepository.kt');

  assert.match(repoSrc, /filter\s*\{\s*it\.category\s*!=\s*AccountVault\.ACCOUNT_CATEGORY\s*\}/);
  assert.doesNotMatch(mainSrc, /btn_dash_edit_ui/, '임의 UI 편집 버튼 제거 확인');
});

test('MemoItem.kt 2단계 계약 필드 및 하위 호환 직렬화 검증', () => {
  const src = kt('model/MemoItem.kt');
  for (const field of ['clientUuid', 'brand', 'taskType', 'source', 'notionLastEditedTime', 'hasConflict', 'contentHash']) {
    assert.match(src, new RegExp(`val\\s+${field}\\s*:`), `MemoItem missing field ${field}`);
    assert.match(src, new RegExp(`put\\("${field}"`), `MemoItem.toJson missing ${field}`);
  }
});

test('docs/index.html (iPhone PWA) 원래 UI 유지 + JS 구문 및 UUID·아이폰PWA·계정제외 뒷단 규격 확인', () => {
  const html = fs.readFileSync(path.join(ROOT, 'docs/index.html'), 'utf8');
  const scriptMatch = html.match(/<script>([\s\S]*?)<\/script>/);
  assert.ok(scriptMatch, 'docs/index.html에 인라인 <script>가 있어야 합니다.');
  assert.doesNotThrow(() => new Function(scriptMatch[1]), 'docs/index.html JS 문법 오류 없음');

  const js = scriptMatch[1];
  assert.match(js, /NOTION_API_VERSION\s*=\s*'2025-09-03'/);
  assert.match(js, /WORK_DS_ID\s*=\s*'fd1c4b02-dbe6-44e8-a94d-1fc5686b45fc'/);
  assert.match(js, /PWA_SOURCE_LABEL\s*=\s*'아이폰PWA'/);
  assert.match(js, /function generateClientUuid\(\)/);
  assert.match(js, /if\s*\(isAccountMemo\(memo\)\)\s*return\s+null;/);
  assert.match(js, /const safeMemos\s*=\s*state\.memos\.filter\(m\s*=>\s*!isAccountMemo\(m\)\)/);
  assert.doesNotMatch(html, /toggle-ui-edit-mode/, '임의 UI 편집 버튼 제거 확인');
});

test('docs/pwa/index.html 아이폰 PWA v1.0.7 기능 동기화(만든 날짜·첨부·확대·음성·빠른 시작) + 목록 카드 만든 날짜 + 서비스워커 캐시 v9 검증', () => {
  const pwaHtml = fs.readFileSync(path.join(ROOT, 'docs/pwa/index.html'), 'utf8');
  const scriptMatch = pwaHtml.match(/<script>([\s\S]*?)<\/script>/);
  assert.ok(scriptMatch, 'docs/pwa/index.html에 인라인 <script>가 있어야 합니다.');
  assert.doesNotThrow(() => new Function(scriptMatch[1]), 'docs/pwa/index.html JS 문법 오류 없음');
  const js = scriptMatch[1];

  // 상세 화면 만든 날짜 (MemoDetailActivity.kt 와 같은 형식)
  assert.match(pwaHtml, /만든 날짜: /);
  assert.match(js, /function fmtCreatedDate\(/);
  // 목록 카드 만든 날짜 (모든 목록 카드 공통 memoCardHtml)
  assert.match(pwaHtml, /\.card-created\s*\{/);
  assert.match(js, /class="card-created">만든 날짜: ' \+ esc\(createdText\)/);
  // v1.0.7 퀵 입력: 최소 첨부 시트(사진/카메라/파일/×), 사진 확대, 사진 줄 위치
  assert.match(js, /data-kind="photo"/);
  assert.match(js, /data-kind="camera"/);
  assert.match(js, /data-kind="file"/);
  assert.match(js, /attach-close/);
  assert.match(js, /photo-zoom/);
  assert.match(js, /photo-strip/);
  assert.match(js, /photosHtml/);
  // 음성 받아쓰기 + iOS Safari 미지원/차단 안내
  assert.match(js, /webkitSpeechRecognition/);
  assert.match(js, /rec\.lang\s*=\s*'ko-KR'/);
  assert.match(js, /'LIVE'/);
  assert.match(js, /'STOP'/);
  assert.match(js, /음성 입력을 사용할 수 없어요/);
  // 메인 화면 빠른 시작 3버튼
  assert.match(pwaHtml, /quick-dock/);
  assert.match(js, /'quick-photo'/);
  assert.match(js, /'quick-voice'/);
  // 기존 계약 유지: 계정 카테고리 제외·백업 JSON photoPaths 호환
  assert.match(js, /var ACCOUNT_CATEGORY = '계정'/);
  assert.match(js, /function exportJson\(\)/);
  assert.match(js, /photoPaths: m\.photoPaths \|\| \[\]/);
  // 서비스워커 캐시 v9
  const sw = fs.readFileSync(path.join(ROOT, 'docs/pwa/sw.js'), 'utf8');
  assert.match(sw, /var CACHE = 'mytodo-pwa-v9'/);
});

test('v1.0.8 위젯 사진 첨부 표시: 이모지 제거 + ic_widget_photo 라인 아이콘(14dp) + v1.0.9 고화질 카메라·확대·다운로드 검증', () => {
  const service = kt('widget/MemoWidgetService.kt');
  const layout = fs.readFileSync(path.join(ROOT, 'app/src/main/res/layout/widget_item_memo.xml'), 'utf8');
  const icon = fs.readFileSync(path.join(ROOT, 'app/src/main/res/drawable/ic_widget_photo.xml'), 'utf8');
  const gradle = fs.readFileSync(path.join(ROOT, 'app/build.gradle.kts'), 'utf8');

  // 제목 문자열에 사진 이모지가 더 이상 붙지 않는다 (text.append 는 별 표시 한 곳뿐)
  assert.doesNotMatch(service, /🖼/);
  assert.equal((service.match(/text\.append\(/g) || []).length, 1);
  // 사진이 있을 때만 라인 아이콘 표시, 글자와 같은 ink·완료 불투명도 적용
  assert.match(service, /val hasPhoto = item\.photoPaths\.isNotEmpty\(\) && item\.category != AccountVault\.ACCOUNT_CATEGORY/);
  assert.match(service, /rv\.setViewVisibility\(R\.id\.item_photo_icon, if \(hasPhoto\) View\.VISIBLE else View\.GONE\)/);
  assert.match(service, /rv\.setInt\(R\.id\.item_photo_icon, "setColorFilter", ink\)/);
  assert.match(service, /rv\.setInt\(R\.id\.item_photo_icon, "setImageAlpha", if \(item\.isDone\) 0x88 else 0xFF\)/);
  // 별(★) 표시는 그대로 유지
  assert.match(service, /text\.append\("  ★"\)/);
  // 레이아웃: 14dp ImageView, 기본 GONE, ic_widget_photo 사용
  assert.match(layout, /android:id="@\+id\/item_photo_icon"/);
  assert.match(layout, /android:layout_width="14dp"[\s\S]*android:layout_height="14dp"/);
  assert.match(layout, /android:src="@drawable\/ic_widget_photo"/);
  assert.match(layout, /android:visibility="gone"/);
  // 아이콘: 24dp 벡터, #222222 라인(둥근 사각 프레임·동그라미·능선 두 개)
  assert.match(icon, /android:viewportWidth="24"/);
  assert.match(icon, /android:strokeColor="#222222"/);
  assert.equal((icon.match(/<path/g) || []).length, 4);
  assert.match(icon, /A1\.9,1\.9/);
  assert.match(icon, /Q6\.68,12\.99/);
  assert.match(icon, /C8\.92,17\.14/);
  // 버전
  assert.match(gradle, /versionCode = 49/);
  assert.match(gradle, /versionName = "1\.0\.10-file-download"/);

  // v1.0.9: 고화질 카메라(TakePicture + FileProvider)
  const manifest = fs.readFileSync(path.join(ROOT, 'app/src/main/AndroidManifest.xml'), 'utf8');
  const filePaths = fs.readFileSync(path.join(ROOT, 'app/src/main/res/xml/file_paths.xml'), 'utf8');
  const quick = kt('QuickInputActivity.kt');
  const detail = kt('MemoDetailActivity.kt');
  const zoomLayout = fs.readFileSync(path.join(ROOT, 'app/src/main/res/layout/dialog_photo_zoom.xml'), 'utf8');
  const downloadIcon = fs.readFileSync(path.join(ROOT, 'app/src/main/res/drawable/ic_download.xml'), 'utf8');
  const zoomBtn = fs.readFileSync(path.join(ROOT, 'app/src/main/res/drawable/bg_zoom_btn.xml'), 'utf8');
  assert.match(manifest, /androidx\.core\.content\.FileProvider/);
  assert.match(manifest, /\$\{applicationId\}\.fileprovider/);
  assert.match(manifest, /@xml\/file_paths/);
  assert.match(filePaths, /files-path[\s\S]*path="memo_photos\/"/);
  assert.match(quick, /ActivityResultContracts\.TakePicture\(\)/);
  assert.match(quick, /FileProvider\.getUriForFile\(this, "\$packageName\.fileprovider", file\)/);
  assert.doesNotMatch(quick, /TakePicturePreview/);
  // EXIF 회전 보정 + OOM 방지 샘플링
  assert.match(quick, /private fun decodeOrientedBitmap\(path: String, maxDim: Int\): Bitmap\?/);
  assert.match(quick, /ExifInterface\.TAG_ORIENTATION/);
  assert.match(quick, /inJustDecodeBounds = true/);
  assert.match(quick, /inSampleSize = sample/);
  assert.match(detail, /private fun decodeOrientedBitmap\(path: String, maxDim: Int\): Bitmap\?/);
  // 사진 탭 확대 + 원본 갤러리 저장(Pictures/PickleMemo)
  assert.match(detail, /setOnClickListener \{ showPhotoZoomDialog\(path\) \}/);
  assert.match(detail, /private fun savePhotoToGallery\(path: String\)/);
  assert.match(quick, /private fun savePhotoToGallery\(path: String\)/);
  assert.match(detail, /Environment\.DIRECTORY_PICTURES \+ "\/PickleMemo"/);
  assert.match(quick, /Environment\.DIRECTORY_PICTURES \+ "\/PickleMemo"/);
  assert.match(detail, /R\.id\.btn_zoom_download/);
  assert.match(zoomLayout, /android:id="@\+id\/btn_zoom_download"/);
  assert.match(zoomLayout, /android:src="@drawable\/ic_download"/);
  assert.match(zoomLayout, /@drawable\/bg_zoom_btn/);
  assert.match(downloadIcon, /android:viewportWidth="24"/);
  assert.match(zoomBtn, /android:shape="oval"/);
});

test('v1.0.10 첨부파일명 표시·열기·다운로드: 파일명 보존 저장 + 파일 칩/카드 + ACTION_VIEW·MediaStore Downloads + versionCode 49 검증', () => {
  const manifest = fs.readFileSync(path.join(ROOT, 'app/src/main/AndroidManifest.xml'), 'utf8');
  const filePaths = fs.readFileSync(path.join(ROOT, 'app/src/main/res/xml/file_paths.xml'), 'utf8');
  const gradle = fs.readFileSync(path.join(ROOT, 'app/build.gradle.kts'), 'utf8');
  const quick = kt('QuickInputActivity.kt');
  const detail = kt('MemoDetailActivity.kt');
  const filesHelper = kt('data/AttachmentFiles.kt');
  const actions = kt('ui/AttachmentActions.kt');
  const chip = fs.readFileSync(path.join(ROOT, 'app/src/main/res/layout/item_file_chip.xml'), 'utf8');
  const row = fs.readFileSync(path.join(ROOT, 'app/src/main/res/layout/item_file_row.xml'), 'utf8');
  const sheet = fs.readFileSync(path.join(ROOT, 'app/src/main/res/layout/dialog_file_actions.xml'), 'utf8');
  const detailLayout = fs.readFileSync(path.join(ROOT, 'app/src/main/res/layout/activity_memo_detail.xml'), 'utf8');
  const openIcon = fs.readFileSync(path.join(ROOT, 'app/src/main/res/drawable/ic_open_file.xml'), 'utf8');

  // 버전
  assert.match(gradle, /versionCode = 49/);
  assert.match(gradle, /versionName = "1\.0\.10-file-download"/);

  // 파일명 보존: files/memo_files/ + FileProvider 경로 + 이름 다듬기/중복 처리
  assert.match(filePaths, /files-path[\s\S]*name="memo_files"[\s\S]*path="memo_files\/"/);
  assert.match(manifest, /WRITE_EXTERNAL_STORAGE[\s\S]*android:maxSdkVersion="28"/);
  assert.match(filesHelper, /const val FILE_DIR = "memo_files"/);
  assert.match(filesHelper, /OpenableColumns\.DISPLAY_NAME/);
  assert.match(filesHelper, /\^\(img\|cam\)_/);
  assert.match(filesHelper, /fun sanitizeName\(raw: String\?\): String/);
  assert.match(filesHelper, /fun uniqueFile\(dir: File, name: String\): File/);
  assert.match(filesHelper, /fun mimeTypeFor\(path: String\): String/);
  assert.match(filesHelper, /fun downloadName\(path: String\): String/);
  assert.match(filesHelper, /"application\/x-hwp"/);

  // 파일 타일 선택 → 일반 파일은 원래 이름으로 복사
  assert.match(quick, /private val pickFileLauncher = registerForActivityResult/);
  assert.match(quick, /pickFileLauncher\.launch\("\*\/\*"\)/);
  assert.match(quick, /private fun copyPickedFileToInternal\(uri: Uri\): String\?/);
  assert.match(quick, /AttachmentFiles\.queryDisplayName\(this, uri\)/);
  assert.match(quick, /AttachmentFiles\.filesDir\(this\)/);
  assert.match(quick, /AttachmentFiles\.uniqueFile\(dir, safeName\)/);
  assert.match(quick, /else -> "파일 메모"/);

  // 파일명 표시: 빠른입력 칩(maxLines=2, ellipsize=end) + 상세 카드
  assert.match(chip, /android:id="@\+id\/txt_file_chip_name"/);
  assert.match(chip, /android:maxLines="2"/);
  assert.match(chip, /android:ellipsize="end"/);
  assert.match(chip, /android:id="@\+id\/btn_file_chip_remove"/);
  assert.match(quick, /R\.layout\.item_file_chip/);
  assert.match(quick, /R\.id\.txt_file_chip_name/);
  assert.match(quick, /AttachmentFiles\.displayName\(path\)/);
  assert.match(quick, /openAttachmentSheet\(path\)/);
  assert.match(row, /android:id="@\+id\/txt_file_row_name"/);
  assert.match(row, /android:maxLines="2"/);
  assert.match(row, /android:ellipsize="end"/);
  assert.match(detailLayout, /android:id="@\+id\/container_detail_files"/);
  assert.match(detail, /R\.layout\.item_file_row/);
  assert.match(detail, /R\.id\.txt_file_row_name/);
  assert.match(detail, /AttachmentFiles\.displayName\(path\)/);
  assert.match(detail, /openAttachmentSheet\(path\)/);

  // 탭 → 열기 / 다운로드 저장 시트
  assert.match(sheet, /android:id="@\+id\/tile_file_open"/);
  assert.match(sheet, /android:id="@\+id\/tile_file_download"/);
  assert.match(sheet, /android:id="@\+id\/txt_file_action_name"/);
  assert.match(sheet, /android:maxLines="2"/);
  assert.match(sheet, /android:ellipsize="end"/);
  assert.match(openIcon, /android:viewportWidth="24"/);
  assert.match(actions, /R\.layout\.dialog_file_actions/);
  assert.match(actions, /R\.id\.tile_file_open/);
  assert.match(actions, /R\.id\.tile_file_download/);

  // 열기: ACTION_VIEW + FileProvider + 읽기 권한
  assert.match(actions, /Intent\(Intent\.ACTION_VIEW\)/);
  assert.match(actions, /FileProvider\.getUriForFile\(activity, "\$\{activity\.packageName\}\.fileprovider", file\)/);
  assert.match(actions, /setDataAndType\(uri, mime\)/);
  assert.match(actions, /FLAG_GRANT_READ_URI_PERMISSION/);

  // 다운로드: Android 10+ MediaStore.Downloads → Download/PickleMemo, IS_PENDING, 완료 토스트
  assert.match(actions, /MediaStore\.Downloads\.EXTERNAL_CONTENT_URI/);
  assert.match(actions, /MediaStore\.Downloads\.DISPLAY_NAME/);
  assert.match(actions, /MediaStore\.Downloads\.MIME_TYPE/);
  assert.match(actions, /Environment\.DIRECTORY_DOWNLOADS \+ "\/PickleMemo"/);
  assert.match(actions, /MediaStore\.Downloads\.IS_PENDING, 1/);
  assert.match(actions, /MediaStore\.Downloads\.IS_PENDING, 0/);
  assert.match(actions, /Environment\.getExternalStoragePublicDirectory\(Environment\.DIRECTORY_DOWNLOADS\)/);
  assert.match(actions, /"다운로드 완료: \$fileName"/);
  assert.match(quick, /AttachmentActions\.showSheet\(this, path\)/);
  assert.match(quick, /AttachmentActions\.tryDownload\(this, path\)/);
  assert.match(detail, /AttachmentActions\.showSheet\(this, path\)/);
  assert.match(detail, /AttachmentActions\.tryDownload\(this, path\)/);
});
