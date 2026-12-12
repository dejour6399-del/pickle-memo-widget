# Pickle Memo Widget (테스트용 안드로이드 프로젝트)

삼성 리마인더처럼 **홈 화면 위젯에서 바로 메모를 적고, 날짜를 자동 저장하며, 노션 DB로 전송**하는 테스트용 안드로이드(Kotlin) 앱입니다.

## 주요 구성
1. **홈 화면 위젯 (`MemoWidgetProvider`, `MemoWidgetService`)**
   - 최근 메모 목록을 날짜·분류·노션 동기화 상태와 함께 표시
   - 상단 `+` 버튼을 누르면 앱 전체를 열지 않고 **반투명 빠른 입력 팝업**이 즉시 실행
   - 항목을 탭하면 완료 체크 토글
2. **빠른 입력 팝업 (`QuickInputActivity`)**
   - 실행 즉시 입력창 포커스 + 키보드 자동 팝업
   - 기본값(`미분류`)으로 한 줄 적고 바로 저장 가능하며, 필요 시 `할 일` / `아이디어` 칩 선택 가능
   - 저장 시 현재 날짜/시간 자동 기록 → 로컬 저장 → 위젯 즉시 갱신 → 노션 API 비동기 전송
3. **메인 타임라인 & 설정 (`MainActivity`)**
   - 날짜별 메모 모아보기 및 미전송 메모 일괄 동기화
   - 우측 상단 `노션 설정`에서 Notion Integration Token과 Database ID 입력

## 노션 데이터베이스(DB) 권장 속성
노션에서 새 데이터베이스를 만들고 아래 속성을 추가하세요.
- `Name` (제목 / Title): 메모 내용
- `Date` (날짜 / Date): 자동 저장된 작성 일시
- `Category` (선택 / Select): `미분류`, `할 일`, `아이디어`
- `Done` (체크박스 / Checkbox): 완료 여부

> 노션 Integration을 생성한 뒤, 해당 데이터베이스 페이지 우측 상단 `•••` → `연결(Connections)`에서 생성한 Integration을 반드시 추가해야 API 전송이 동작합니다.

## 빌드 및 테스트 방법
1. **Android Studio**에서 `pickle-memo-widget` 폴더를 엽니다.
2. Gradle Sync가 완료되면 안드로이드 폰을 USB 디버깅으로 연결하거나 `Build > Build Bundle(s) / APK(s) > Build APK(s)`로 APK를 생성합니다.
3. 폰에 설치 후 홈 화면 길게 누르기 → **위젯** → **빠른 메모** 위젯을 추가합니다.
