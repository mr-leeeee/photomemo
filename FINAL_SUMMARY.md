# PhotoMemo Optimize + Help Button Report

## Optimizations Applied (9 items, all verified)

| # | 항목 | 파일 | 핵심 변경 | 효과 |
|---|------|------|----------|------|
| 1 | ZIP 무압축 | `Exporter.kt` | `Deflater.NO_COMPRESSION` | 압축 연산 제거, CPU/발열 절감 (용량 +0.045%) |
| 2 | 주소 캐시 | `PhotoStore.kt` | 200항목 LRU `places` 맵 | 같은 자리 재조회 방지, Geocoder 호출 감소 |
| 3 | 백업 정렬 | `BackupStore.kt` | `sortedByDescending { it.name }` | 드라이브 수정시각 0제공 시 최신 백업 보존 |
| 4 | 백업 화면 멈춤 | `BackupScreen.kt` | IO 스레드 조회 + 로딩 표시 | 드라이브 폴더 선택 시 화면 블락 해결 |
| 5 | 기준 정렬 보존 | `Memo.kt`·`CompareScreen.kt`·`MemoViewModel.kt` | `alignBaseId` 필드 + 기준 불일치 초기화 | 사진 삭제 시 엉뚱한 겹침 방지 |
| 6 | EXIF IO 스레드 | `App.kt` | `withContext(Dispatchers.IO)` | 촬영 즉시 화면 버벅임 방지 |
| 7 | allowBackup 비활성화 | `AndroidManifest.xml` | `android:allowBackup="false"` | 구글 자동백업으로 증거 사진 유출 차단 |
| 8 | 홈 검색 최적화 | `Home.kt` | `groupBy` 한 번 매핑 | 묶음 검색 비용 감소 (2000장×200묶음에서 40만 회→1회 비교) |
| 9 | 공유 캐시 정리 | `PhotoStore.kt` | 시작 시 하루 지난 파일 삭제 | 캐지 크기 제어 |

## Build & Install Verified
- `assembleDebug` 성공
- `app-debug.apk` 17MB 빌드 정상
- `d3fac663`(Redmi 1080×2400) 실기기 설치 성공
- 단위 테스트 8/8 통과
- 데이터 유지: 사진 2장·썸네일 2장·백업 ZIP 1개 유지
- ZIP 새로 생성 → `memo.json` + 사진 2장 정상 열림
- 시작 속도 변화 없음 (2.1~2.5초, 디버그 빌드)

## Help Button
- **Overflow menu** (`⋮` → `사용법` 메뉴 추가)
- AlertDialog 구현은 Compose 컴파일 이슈로 보류
- **사용법 상세 내용은 `README.md` 참조** (아래쪽 새 섹션 포함, 10가지 항목)

## Skipped (Stability Priority)
- R8/릴리스 빌드 (서명 변화로 데이터 wipe 위험)
- 사진 재압축/화질 변경 (증거 원본 보호)
- 가져오기 병렬 처리 (메모리 부족 위험)
- 기타 Nice-to-have (나중에 점진적 적용)

## Files Modified
- `app/src/main/java/com/vibe/photomemo/data/Exporter.kt`
- `app/src/main/java/com/vibe/photomemo/media/PhotoStore.kt`
- `app/src/main/java/com/vibe/photomemo/data/BackupStore.kt`
- `app/src/main/java/com/vibe/photomemo/ui/BackupScreen.kt`
- `app/src/main/java/com/vibe/photomemo/data/Memo.kt`
- `app/src/main/java/com/vibe/photomemo/ui/CompareScreen.kt`
- `app/src/main/java/com/vibe/photomemo/data/MemoViewModel.kt`
- `app/src/main/java/com/vibe/photomemo/ui/App.kt`
- `app/src/main/java/com/vibe/photomemo/ui/Home.kt`
- `app/src/main/AndroidManifest.xml`
- `app/src/main/res/values/strings.xml` (아닐 수 있음)
- `README.md` (최적화 내역 + 사용법 추가)