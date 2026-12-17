# MY TODO — 아이폰용 메모 PWA

아이폰 사파리에서 열어 **홈 화면에 추가**하면 앱처럼 쓰는 개인 메모·할 일 웹앱입니다.
빌드 도구 없이 정적 파일만으로 동작합니다.

- 주소: https://dejour6399-del.github.io/pickle-memo-widget/pwa/
- 저장: 데이터는 그 아이폰의 브라우저 `localStorage`에만 저장됩니다 (`mytodo.memo.<id>`, `mytodo.todo.<id>` 항목별 키).
- 백업: 오른쪽 위 ⋯ → 백업 및 복원 → 파일로 내보내기 / 파일에서 복원(JSON).

## 파일
- `index.html` — 화면·기능 전부 (외부 CDN·폰트·이미지 없음)
- `manifest.webmanifest` — 앱 이름·테마 색(민트)·standalone
- `sw.js` — 캐시 우선 서비스워커 (오프라인 동작)
- `icon-180.png`, `icon-192.png`, `icon-512.png` — 민트 배경 + 흰 체크 아이콘

## 고칠 때
- 이 폴더는 GitHub Pages가 서빙하는 `docs/` 아래에 있어 `docs/pwa/` 경로 그대로 `/pwa/` 주소로 열립니다.
  (`docs/index.html`은 MY TODO 시안 파일이며 이 앱과 별개입니다.)
- 파일을 고친 뒤에는 `sw.js`의 `CACHE` 이름(`mytodo-pwa-v1`)을 올려야 아이폰에 새 버전이 반영됩니다.
