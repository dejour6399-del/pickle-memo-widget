# MY TODO — 아이폰용 메모 PWA

아이폰 사파리에서 열어 **홈 화면에 추가**하면 앱처럼 쓰는 개인 메모·할 일 웹앱입니다.
안드로이드 `MY TODO` 앱(v1.0.7)과 같은 라이트 UI·색·3×2 요약 카드·카테고리 카드·움직이는 GIF 아이콘·분홍 `+` 버튼을 그대로 옮겼습니다.
빌드 도구 없이 정적 파일만으로 동작하며, 외부 CDN·폰트·이미지는 없습니다.

- 주소: https://dejour6399-del.github.io/pickle-memo-widget/pwa/
- 저장: 데이터는 그 아이폰의 브라우저 `localStorage`에만 항목별 키로 저장됩니다.
  - 메모: `mytodo.memo.<id>` (안드로이드 `MemoItem` JSON과 같은 모양)
  - 카테고리: `mytodo.cat.<id>` (`{name, colorHex, iconKey, order}`)
  - 설정: `mytodo.meta` (마지막 카테고리·최근 검색·카테고리 접기 상태)
  - 예전 버전의 `mytodo.memo.<id>`(제목/본문)와 `mytodo.todo.<id>` 항목은 처음 열 때 자동으로 새 형식 메모로 옮겨집니다.
- 기본 카테고리: `할 일`, `아이디어`, `계정`, `미분류` 4개 (따님용 개인 메모장이라 `Gem's 업무`·드라이브 동기화는 넣지 않았습니다).
- 백업: 대시보드 오른쪽 위 ⋮ → 백업 및 복원 → 파일로 내보내기 / JSON 파일에서 불러오기.
  - 내보내기 파일은 안드로이드 `MY TODO` 백업과 같은 `{ "categories": [...], "memos": [...] }` 형식이라 서로 불러올 수 있습니다.
  - 가져오기는 합치기(새 id만 추가) 방식입니다.
- v1.0.7 기능 동기화 (2026-12-18)
  - 상세 화면 아래 `만든 날짜: YY. M. D.` 표시, 목록 카드에도 제목·하위 항목 아래에 작은 회색 글씨로 `만든 날짜: YY. M. D.` 표시. 첨부 사진은 88px 썸네일로 보이고 누르면 전체 화면 확대.
  - 새 리마인더: 첨부 시트(`사진` / `카메라` / `파일` / `×`), 카테고리 줄 바로 아래 72px 사진 썸네일(누르면 전체 화면 확대·×로 닫기, 모서리 ×로 삭제).
  - 음성 받아쓰기: Web Speech API(`SpeechRecognition`/`webkitSpeechRecognition`, `ko-KR`)로 `LIVE`/`STOP` 배지와 타이머, 일시정지·재개·중지. iOS Safari 가 Web Speech API 를 막거나 지원하지 않으면 키보드 받아쓰기 안내를 띄웁니다.
  - 메인 화면에 안드로이드 홈 위젯 3버튼에 맞춘 빠른 시작(`✓ 새 메모` · `📷 사진` · `● 녹음`) 추가.
  - 첨부 사진 데이터는 localStorage(5MB) 대신 IndexedDB `mytodo-pwa-photos` 에 보관하고 메모 `photoPaths` 에는 `pwa:<id>` 참조만 둡니다. 내보내기 JSON 에는 참조가 들어가고, 다른 기기의 사진 데이터는 옮겨가지 않습니다.
  - 아이폰 PWA 에는 안드로이드 홈 화면 위젯이 없어 홈 위젯 대신 메인 화면 빠른 시작 버튼을 씁니다.

## 파일
- `index.html` — 화면·기능 전부 (단일 파일)
- `gifs/gif_*.gif` — 안드로이드 앱 `res/raw` 에서 그대로 복사한 Lordicon GIF 아이콘 35종 (80×80, 오프라인 동작)
- `manifest.webmanifest` — 앱 이름·테마/배경 색(`#F6F6F8` / `#FFFFFF`)·standalone
- `sw.js` — 캐시 우선 서비스워커 (`mytodo-pwa-v9`, HTML·CSS·JS·아이콘·GIF 전부 사전 캐시)
- `icon-180.png`, `icon-192.png`, `icon-512.png` — 앱 아이콘

## 고칠 때
- 이 폴더는 GitHub Pages가 서빙하는 `docs/` 아래에 있어 `docs/pwa/` 경로 그대로 `/pwa/` 주소로 열립니다.
  (`docs/index.html`은 MY TODO 시안 파일이며 이 앱과 별개입니다.)
- 파일을 고친 뒤에는 `sw.js`의 `CACHE` 이름(`mytodo-pwa-v9`)을 올려야 아이폰에 새 버전이 반영됩니다.
- GIF를 추가하거나 바꾸면 `sw.js`의 `GIFS` 목록에도 넣어야 오프라인에서 빠지지 않습니다.
