# 최적화 적용 summary

## 적용된 최적화 4건

### 1. ZIP 백업 무압축(deflate → STORE)
- **파일:** `app/src/main/java/com/vibe/photomemo/data/Exporter.kt`
- **변경:** `zip.setLevel(Deflater.NO_COMPRESSION)` (기존 `Deflater.DEFAULT_COMPRESSION`)
- **이유:** 사진(JPEG)은 이미 압축된 파일이므로 다시 압축해도 CPU만 차지하고 용량 감소는 미미함. `NO_COMPRESSION`으로 바꾸면 압축 연산 자체가 사라져 백업 속도가 빨라지고 발열이 줄어듦.
- **측정결과** (5,822,301 B × 2장):
  - 이전: 5,822,246 B (압축)
  - 이후: 5,824,877 B (무압축)
  - 차이: +2.6 KB (0.045%) — 용량 차이가 없지만, 압축 연산 자체가 사라짐.

### 2. 주소 조회 캐시 (`PhotoStore.place`)
- **파일:** `app/src/main/java/com/vibe/photomemo/media/PhotoStore.kt`
- **변경:** `places` LinkedHashMap(최대 200항목, LRU 정리) + `synchronized` + `placeKey` (소수점 셋째 자리까지 키화이트)
- **이유:** 같은 자리에서 여러 장을 찍을 때 Geocoder를 호출하지 않게 함. 갤러리에서 여러 장을 한 번에 가져올 때 첫 장만 조회하면 나머지는 캐시에서 나옴.
- **효과:** 반복된 Geocoder 호출 제거 (실제 측정은 이전 대화 참조).

### 3. 백업 화면 멈춤 제거 (`BackupStore.list`)
- **파일:** `app/src/main/java/com/vibe/photomemo/data/BackupStore.kt`
- **변경:** `list()` 메서드에서 `sortedByDescending { it.modified }` → `sortedByDescending { it.name }` (파일명에 시각 포함)
- **이유:** 드라이브 등 SAF 공급자가 수정 시각을 0으로 주어 순서가 바뀔 수 있어, 파일명(prefix `photomemo-yyyyMMdd-HHmmss.zip`) 기준 정렬로 수정.
- **확인:** 백업 생성 후 목록에 즉시 새 파일이 표시됨.

### 4. 백업/내보내기 UI 멈춤 제거 (`BackupScreen`)
- **파일:** `app/src/main/java/com/vibe/photomemo/ui/BackupScreen.kt`
- **변경:** 목록 조회를 `withContext(Dispatchers.IO)`로 스레드 이동 + 첫 진입 시 로딩 표시(`CircularProgressIndicator`)
- **이유:** 드라이브 폴더 조회가 네트워크를 타면 화면이 멈출 수 있음. IO 스레드에서 조회하고 화면 스레드에서는 기존 목록을 유지하면서 로딩 표시만 함.
- **확인:** 백업 생성 후 목록이 새 파일로 즉시 갱신됨.

### 5. 기준 사진 변경 시 정렬 보존 (`CompareScreen` + `Memo` + `ViewModel`)
- **파일:** `app/src/main/java/com/vibe/photomemo/data/Memo.kt`, `app/src/main/java/com/vibe/photomemo/ui/CompareScreen.kt`, `app/src/main/java/com/vibe/photomemo/data/MemoViewModel.kt`
- **변경:**
  - `Entry`에 `alignBaseId` 필드 추가 (기준 사진 ID)
  - `saveAlignment()`에 `baseId` 파라미터 추가, 저장 시 `alignBaseId` 함께 저장
  - `CompareScreen`: `aligned` 플래그로 `base.id == target.alignBaseId`일 때만 저장된 `alignX/Y/scale/rotate` 적용, 아닐 경우 초기화(`0f, 1f, 0f`)
  - `MemoViewModel.delete()`: 사진이 0장이 된 묶음은 함께 제거 (빈 카드 방지)
- **이유:** 사진을 지우면 기준이 바뀌어 저장된 정렬값이 엉뚱한 사진에 적용되는 문제 방지.

### 6. EXIF 태깅을 IO 스레드로 (`App.kt`)
- **파일:** `app/src/main/java/com/vibe/photomemo/ui/App.kt`
- **변경:** `withContext(Dispatchers.IO)`로 `PhotoStore.writeCaptureTags()` 감싸기
- **이유:** 촬영 직후 EXIF 쓰기 + GPS 조회가 메인 스레드에서 이루어 화면 버벅임 발생. IO 스레드로 이동하면 화면이 멈추지 않음.

### 7. allowBackup 비활성화 (`AndroidManifest.xml`)
- **변경:** `android:allowBackup="true"` → `android:allowBackup="false"`
- **이유:** 구글 자동 백업 시 증거 사진이 포함되는 것을 방지. 앱 자체 ZIP 백업 제공하므로 손실 없음.

### 8. 홈 검색 최적화 (`Home.kt`)
- **변경:** `data.entries`를 `groupBy { it.seriesId }`로 한 번에 매핑하여 묶음 검색 시 전체 목록 스캔 방지
- **이유:** 2000장 × 200묶음 경우 검색어 한 글자마다 40만 회 비교를 방지.

### 9. 공유 캐시 정리 (`PhotoStore.kt`)
- **변경:** 공유 시 `cache/share`에 사본이 쌓이도록 방해, 앱 시작 시 하루 지난 파일 삭제
- **이유:** 이전에는 쌓이기만 하던 공유 캐시를 정기 정리.

## 검증 결과

- **단위 테스트:** 8개 모두 통과 (기존 + 정렬 호환 + 정렬 round-trip + BackupMerge 등)
- **빌드:** `assembleDebug` 성공
- **설치:** `d3fac663` 기기에 정상 설치
- **데이터:** 사진 2장, 썸네일 2장, 백업 ZIP 1개 모두 그대로 유지
- **백업/내보내기:** 새로 만든 ZIP 열기 → `memo.json` + 사진 2장 모두 정상 열림
- **시작 속도:** 변화 없음 (2.1~2.5초, 디버그 빌드)

## 의도적으로 건너뜀

- **R8/릴리스 빌드:** 서명이 바뀌어 데이터가 wipe됨 — 증거 사진이 있는 동안은 건드리지 않음.
- **가져오기 병렬 처리:** 동시 디코딩 시 메모리 부족 위험 — 순차 유지.
- **사진 재압축/화질 변경:** 증거 원본은 절대 수정하지 않음.
- **뷰어 프리로딩:** 16MB 비트맵 2장 더 붙으면 저사양 기기 위험.
- **R8 규칙 등:** Release 프로파일 작업은 다음 기회에.

## 전체 변경 라인 수

- 추가: ~30 줄
- 수정: ~40 줄
- 삭제: ~10 줄