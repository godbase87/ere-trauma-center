# 에레 중층외상센터 Android 앱 프로젝트

## 포함 기능
- 닉네임 + 공용 가입 코드 회원가입
- 관리자 닉네임/인증 코드 로그인
- 요일별 레이드 일정 조회
- 시간별 어비스 보스 일정 조회
- 관리자 일정 등록
- GitHub Actions에서 APK 빌드

## 빌드 전에 필요한 설정
이 프로젝트는 Supabase를 백엔드로 사용합니다. 앱의 `app/build.gradle.kts`에서 아래 두 값을 실제 프로젝트 값으로 바꿔야 합니다.

- `SUPABASE_URL`: Supabase 프로젝트 URL
- `SUPABASE_ANON_KEY`: Supabase anon/public key

현재는 안전을 위해 예시 문자열이 들어 있습니다. 실제 값으로 바꾸지 않으면 앱이 백엔드에 연결되지 않습니다.

## 데이터베이스 설정
Supabase SQL Editor에서 `supabase/ere_app_setup.sql` 전체를 실행합니다.
기존 홈페이지 테이블은 삭제하거나 변경하지 않도록 작성된 앱 전용 SQL입니다.

## GitHub 업로드
압축을 푼 뒤 ZIP 파일 자체가 아니라 **압축 안의 파일과 폴더 전체**를 GitHub 저장소 루트에 업로드합니다. `.github` 폴더도 포함해야 자동 빌드가 작동합니다.

## APK 받기
GitHub 저장소의 Actions 탭에서 `Build Android APK` 실행이 끝나면 해당 실행 항목의 Artifacts에서 `ere-trauma-center-debug-apk`를 다운로드합니다.

## 참고
- Android Studio에서 열 수 있는 기본 Gradle 프로젝트입니다.
- GitHub Actions가 Gradle Wrapper를 생성한 뒤 빌드합니다.
- 실제 휴대폰 설치 전 Supabase URL/key 및 SQL 설정이 필요합니다.
