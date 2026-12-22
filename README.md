# SUNRISE Time

강릉의 일출을 친구들과 같은 시각에 보기 위한 Minecraft 1.20.1 서버 모드입니다. 서버의 한국 표준시(KST)에 맞춰 오버월드 하늘과 계절을 계산합니다. 한 계절은 기본 현실 3일이며 관리자가 게임에서 변경할 수 있습니다.

> **AI 사용 안내** — 이 모드의 소스 코드와 테스트 코드 작성, 서버 테스트 및 문서 작성에 OpenAI Codex를 사용했습니다.

| 구분 | 프로젝트 GitHub | 용도와 설치 위치 | 대상 버전과 근거 | 공식 다운로드 |
|---|---|---|---|---|
| 직접 필수 | [Minecraft Forge](https://github.com/MinecraftForge/MinecraftForge) | 모드 로더, 서버와 클라이언트 | [1.20.1 소스](https://github.com/MinecraftForge/MinecraftForge/tree/1.20.1), 빌드 대상 47.4.0 | [Forge](https://files.minecraftforge.net/net/minecraftforge/forge/index_1.20.1.html) |
| 직접 필수 | [Serene Seasons](https://github.com/Glitchfiend/SereneSeasons) | 계절·농업·환경, 서버와 클라이언트 | [1.20.1 소스](https://github.com/Glitchfiend/SereneSeasons/tree/61df18c2029d50e1294e7fc8d61824bbd6facb75), 검증 9.1.0.3 | [Modrinth](https://modrinth.com/mod/serene-seasons/version/WMrhrybF) |
| 간접 필수 | [GlitchCore](https://github.com/Glitchfiend/GlitchCore) | Serene Seasons 선행 라이브러리, 서버와 클라이언트 | [필수 선언](https://github.com/Glitchfiend/SereneSeasons/blob/61df18c2029d50e1294e7fc8d61824bbd6facb75/forge/src/main/resources/META-INF/mods.toml), [검증 0.0.1.1](https://github.com/Glitchfiend/SereneSeasons/blob/61df18c2029d50e1294e7fc8d61824bbd6facb75/gradle.properties) | [Modrinth](https://modrinth.com/mod/glitchcore/version/pYPZ5MNI) |

**개발 상태** — Java 17 전체 빌드와 전용 서버 무인 테스트를 통과했습니다. 위 두 모드의 배포 JAR을 Modrinth SHA-512로 확인하고 mods.toml 및 연동 메서드를 대조했습니다. 클라이언트 접속은 미검증입니다. [빌드 설정](build.gradle)과 [모드 선언](src/main/resources/META-INF/mods.toml)은 Forge 47.4.0을 대상으로 하며 선언상 허용 범위는 47.3.0 이상 48 미만입니다. SUNRISE Time은 서버에만 설치하도록 설계했습니다. Serene Seasons가 필수이므로 시간 단독 구성은 지원하지 않습니다.

## 호환 확인 대상

| 프로젝트 | 확인할 내용 | 상태 |
|---|---|---|
| [SeasonHud](https://github.com/IanMods/SeasonHud) | 클라이언트 세부 계절 표시 | 미검증 |
| [Snow! Real Magic!](https://github.com/Snownee/SnowRealMagic) | 눈 쌓임과 해빙 | 미검증 |
| [Immersive Snow Reloaded](https://github.com/CerealCamera/Immersive-Seasons) | [배포 페이지](https://www.curseforge.com/minecraft/mc-mods/immersive-snow-reloaded)에서 현재 이름 Immersive Seasons와 소스 확인 | 적설 연동 미검증 |

## 설치와 운영 준비

1. 서버를 종료하고 월드와 설정을 백업합니다. 기존 월드의 일수·달 위상과 `/gamerule doDaylightCycle`, `/gamerule doSeasonCycle` 값을 기록합니다.
2. Java 17과 Forge 1.20.1을 설치하고 양쪽의 `mods/`에 같은 Forge용 GlitchCore와 Serene Seasons를 넣습니다. 선택한 배포본의 필수 버전과 아래 연동 API를 먼저 확인합니다. 서버의 `mods/`에 [sunrise_time-1.0.2.jar](https://github.com/F-iS-ma/SUNRISE-Time/releases/download/v1.0.2/sunrise_time-1.0.2.jar)를 넣고 이전 버전 JAR은 제거합니다.
3. 최초 실행으로 생성되는 `config/sunrise_time/settings.properties`를 편집합니다. [주석 포함 예제](src/main/resources/settings.properties)의 좌표와 기간은 임의 예시입니다. 실제 강릉 관측점의 위도·경도와 출처를 운영자가 확정한 뒤 교체하세요. 기본값은 비활성입니다. 기존 설치에서는 설정 파일이 자동 교체되지 않으므로 강릉 좌표로 변경한 뒤 해당 좌표의 일출·일몰 자료를 다시 확보하세요.
4. [API 설정 안내](#api-인증키-발급과-서버-설정)에 따라 자료를 준비하고 `validate`와 `forecast`로 확인한 뒤 `enabled=true`로 변경하고 `/sunrisetime reload`를 실행합니다. 기간은 KST 기준 양 끝 날짜를 포함하며 최대 366일입니다. 기간 밖에서는 원래 규칙을 사용합니다.

```properties
enabled=false
latitude=37.75
longitude=128.9
from=2026-12-31
to=2027-01-02
riseOffset=-785
setOffset=785
intervalTicks=5
epoch=
first=WINTER
```

`first`는 SPRING, SUMMER, AUTUMN, WINTER 중 하나입니다. `epoch`는 UTC 시각(예: 2026-12-31T15:00:00Z = 2027년 1월 1일 KST 자정)입니다. 빈칸이면 월드 최초 활성화 때 정한 값을 재사용합니다. 새 기준 시각을 명시하면 그때부터 다시 계산합니다.

## 관리자 명령어

콘솔 또는 권한 레벨 2 이상에서 사용합니다. 게임에서는 앞에 /를 붙입니다.

| 명령어 | 동작 |
|---|---|
| `/sunrisetime seasonDays` | 월드의 한 계절과 전체 주기 길이 조회 |
| `/sunrisetime seasonDays 7` | 한 계절을 현실 7일, 한 바퀴를 28일로 변경. 1~365 사이 정수 |
| `/sunrisetime seasonDays 3` | 기본 길이 3일, 전체 12일로 복귀 |
| `/sunrisetime status` | KST, 위치, 오늘 자료와 출처, 게임 시각, 활성 시 계절·세부 단계와 다음 전환 |
| `/sunrisetime prefetch 2026-12-31 2027-01-02` | 양 끝에 하루씩 더해 5일분 비동기 조회 |
| `/sunrisetime forecast 2027-01-01` | 메모리에 읽은 날짜의 일출·일몰, 출처와 조회 시각 확인 |
| `/sunrisetime validate` | 운영 기간과 앞뒤 하루의 누락 날짜 확인 |
| `/sunrisetime reload` | 설정과 자료 다시 읽기. 잘못된 설정이면 이전 설정 유지 |
| `/sunrisetime resync` | 현재 설정과 메모리 자료로 즉시 보정 |

**1.0.2 업데이트** — 새 월드는 한 계절 72시간, 세부 계절 24시간, 전체 주기 12일입니다. 기존 월드는 저장된 주기를 유지합니다. 기존 월드에도 기본값을 적용하려면 관리자가 `/sunrisetime seasonDays 3`을 실행하세요.

한 계절의 절반을 지났을 때 3일에서 7일로 바꾸면 다음 계절까지 3일 12시간이 남습니다. 한 계절은 초·중·후반으로 균등하게 나뉩니다. 길이와 보정 기준은 월드 루트의 `sunrise_time.properties`에 저장합니다. 재시작·무인 시간까지 현실 경과 시간에 포함합니다. 서버 시계를 정확히 유지하세요.

## API 인증키 발급과 서버 설정

**공식 자료를 새로 받을 때만 인증키가 필요합니다.** 서버를 켜면 기존 캐시와 수동 자료를 읽습니다. 새 기간의 자료는 관리자가 직접 `prefetch`로 요청해야 합니다.

### 1. 인증키 발급

1. [공공데이터포털의 한국천문연구원 출몰시각 정보](https://www.data.go.kr/data/15012688/openapi.do)에 로그인하고 **활용신청**을 누릅니다.
2. 활용 목적을 입력하고 신청합니다. 승인 후 마이페이지에서 해당 서비스의 인증키를 확인합니다.
3. 인코딩과 디코딩 키가 함께 표시되면 **디코딩(Decoding)** 키를 복사합니다. 모드가 요청할 때 한 번 인코딩합니다.

### 2. 서버에 인증키 등록

서버를 정상 종료하고 아래에서 실행 환경에 맞는 방법 하나를 사용하세요. 키는 서버에만 등록합니다. 채팅, 설정 파일, 시작 스크립트, Git 저장소에 키를 적지 마세요. **환경변수 변경은 서버를 다시 시작해야 적용됩니다.** 게임의 `reload`로는 반영되지 않습니다.

- **Windows** — 시작 메뉴에서 ‘계정의 환경 변수 편집’을 검색합니다. 서버 실행 계정의 사용자 변수에서 ‘새로 만들기’를 누르고 이름에 `KASI_SERVICE_KEY`, 값에 디코딩 키를 입력합니다. 확인을 누른 뒤 새 명령 프롬프트에서 서버 폴더로 이동해 `run.bat`을 실행합니다.
- **호스팅 관리 패널** — 서버의 비밀 변수 설정에 `KASI_SERVICE_KEY`를 추가하고 저장한 뒤 서버를 재시작합니다.
- **Linux (Bash)** — 서버 폴더에서 아래 명령을 실행하고 입력 안내가 나오면 키를 붙여넣고 Enter를 누릅니다. 입력 내용은 화면에 표시되지 않습니다. 이 방법은 이번 실행에만 적용됩니다.

```bash
read -rsp '인증키 입력: ' KASI_SERVICE_KEY
echo
KASI_SERVICE_KEY="$KASI_SERVICE_KEY" bash run.sh nogui
unset KASI_SERVICE_KEY
```

### 3. 운영 기간 자료 받기

예를 들어 2026년 12월부터 2027년 1월까지 운영한다면 `config/sunrise_time/settings.properties`에서 관측 좌표를 확인하고 `from=2026-12-01`, `to=2027-01-31`로 설정합니다. 자료 준비 중에는 `enabled=false`로 두어도 됩니다.

게임에서 아래 명령을 한 줄씩 실행합니다. 서버 콘솔에서는 첫 글자 `/`를 빼세요. **먼저 설정을 다시 읽고 완료 메시지가 뜨면 자료를 요청합니다.**

```text
/sunrisetime reload
/sunrisetime prefetch 2026-12-01 2027-01-31
```

전날 일몰과 다음 날 일출까지 계산할 수 있도록 2026년 11월 30일부터 2027년 2월 1일까지 조회합니다. 작업이 끝나면 다음 명령으로 확인합니다.

```text
/sunrisetime validate
/sunrisetime forecast 2027-01-01
```

- `누락 없음`이 표시되고 새해 일출·일몰 시각 옆에 `KASI`가 있는지 확인합니다. `MANUAL`은 수동 자료, `TEST`는 가상 자료입니다. 누락 검사에는 두 자료도 포함됩니다.
- `KASI_SERVICE_KEY` 오류가 나오면 서버 실행 계정과 환경변수 이름을 확인하고 재시작합니다. 조회 실패가 계속되면 승인 상태, 키 종류, 호출 한도, 관측지와 아래 장애 대응 항목을 확인하세요.
- 준비가 끝나면 `enabled=true`로 바꾸고 `/sunrisetime reload` 완료 후 `/sunrisetime status`를 확인합니다. 설정한 운영 기간 안에서만 동기화됩니다.

## 일출 자료와 장애 대응

공공데이터포털에 표시된 개발계정 신청 가능 트래픽은 10,000건입니다. 승인된 한도를 확인하세요. [공식 활용 가이드 v1.2](https://www.data.go.kr/cmm/cmm/fileDownload.do?atchFileId=FILE_000000002694817&fileDetailSn=1)는 좌표에 가까운 지역이 반환된다고 설명합니다. 응답 location이 강릉과 정확히 일치하지 않으면 저장하지 않습니다. 강릉이 제공되지 않으면 관측지를 확인한 수동 자료가 필요합니다. 실제 키를 사용한 조회는 미검증입니다.

- 구현은 HTTPS `B090041/openapi/service/RiseSetInfoService/getLCRiseSetInfo`에 `locdate=yyyyMMdd`, 십진도 `latitude`·`longitude`, `dnYn=Y`, `ServiceKey`를 전송합니다. KST HHmmss 또는 HHmm 형식의 sunrise·sunset, 날짜 일치, XML 결과 코드 00과 단일 항목을 요구합니다. 서버 환경변수 `KASI_SERVICE_KEY`에 디코딩된 키를 넣고 서버를 시작하세요. 키를 명령어·저장소에 적거나 HTTP 디버그 로그를 켜지 마세요.
- 연결 제한 5초, 요청 제한 12초, 실패 시 한 번 재시도합니다. 중복 작업을 막고 정상 캐시를 재사용합니다. `config/sunrise_time/cache/위도,경도/날짜.csv`에 검증 후 원자적으로 저장합니다. 조회 후 키 없이 오프라인 운영할 수 있습니다.
- [가상 자료](examples/manual.csv)를 `config/sunrise_time/manual.csv`로 복사하면 예시 좌표로 키 없이 조회 명령을 시험할 수 있습니다. TEST는 임의 자료입니다. 운영 전에 제거하세요. 수동 자료는 십진 위도, 경도, Asia/Seoul, 날짜, MANUAL, 일출 HHmmss, 일몰 HHmmss, 조회 시각 UTC 순서입니다. 초를 생략한 HHmm도 입력할 수 있습니다. 좌표는 예제처럼 불필요한 끝자리 0을 생략하세요.
- KASI 캐시가 손상되거나 없으면 같은 위치·날짜의 수동 자료를 사용합니다. 둘 다 없으면 해당 구간은 기존 낮밤 규칙으로 돌아가고 계절은 계속 동기화합니다. 누락 경고를 확인하고 재조회하세요. 추정값이나 다른 지역 값은 자동으로 넣지 않습니다.

## 하늘과 계절 연동

일출~일몰과 일몰~다음 일출을 별도로 선형 보간합니다. 자정 전후에는 같은 밤 구간을 사용합니다. 바닐라 천체 각도 공식에서 태양 중심이 지평선에 놓이는 각도 0.75와 0.25를 기준으로 0틱과 12000틱에 각각 −785, +785틱을 더했습니다. 실제 지형·셰이더·태양 상단 노출은 미검증입니다. 평평한 지평선에서 촬영 후 두 오프셋을 ±2000틱 내에서 조정하세요.

최초 월드 일수와 태양 주기 차이를 저장하고 오버월드의 dayTime만 갱신합니다. gameTime과 서버 틱 속도는 건드리지 않습니다. 낮밤 자동 진행을 끄고 바닐라 시간 패킷을 사용합니다. intervalTicks는 서버 계산 간격(1~20)입니다. 침대 사용과 리스폰 설정은 취소하지 않으며 수면 완료 시 시각 변경을 막습니다. 게임 규칙은 차원 간 공유되므로 다른 차원과 저TPS에서의 표시를 확인해야 합니다. 다른 시간 모드는 끄세요. 활성 중 /time 변경은 다음 보정 때 덮어씁니다.

[SeasonHelper](https://github.com/Glitchfiend/SereneSeasons/blob/1.20.1/common/src/main/java/sereneseasons/api/season/SeasonHelper.java)는 조회용입니다. [SeasonTime](https://github.com/Glitchfiend/SereneSeasons/blob/1.20.1/common/src/main/java/sereneseasons/season/SeasonTime.java)의 주기 길이에 맞춰 [SeasonHandler](https://github.com/Glitchfiend/SereneSeasons/blob/1.20.1/common/src/main/java/sereneseasons/season/SeasonHandler.java)의 저장값을 갱신합니다. doSeasonCycle을 끄고 sendSeasonUpdate로 이벤트와 패킷을 전달합니다. [클라이언트](https://github.com/Glitchfiend/SereneSeasons/blob/1.20.1/common/src/main/java/sereneseasons/season/SeasonHandlerClient.java)가 자체 진행하므로 20서버틱마다, 접속·차원 전환·세부 계절 변경 시 보정합니다. 작물·눈 처리는 원 모드가 담당합니다. 해당 내부 API가 다른 배포본은 연동이 중지될 수 있습니다.

## 비활성화와 복구

`enabled=false`로 바꾸고 reload 후 두 규칙이 복구됐는지 확인한 다음 서버를 정상 종료하고 SUNRISE JAR을 제거합니다. 비정상 종료 후 바로 제거했다면 월드 설정의 day와 cycle 또는 기록해 둔 원래 값으로 `/gamerule doDaylightCycle true`, `/gamerule doSeasonCycle true`를 실행하세요. 원래 false였다면 false를 사용합니다. 시각과 계절 자체는 자동으로 과거로 되돌리지 않습니다. 정확한 원상 복원은 백업을 사용하세요.

## 빌드와 검증

JDK 17에서 저장소 루트 기준으로 실행합니다. Windows에서는 gradlew.bat을 사용합니다.

```sh
./gradlew -PcoreOnly clean check
./gradlew clean build
```

첫 명령은 Forge 없이 [검증 코드](src/test/java/sunrise/Checks.java)를 실행합니다. 두 번째는 ForgeGradle과 Minecraft 다운로드가 필요하며 성공 시 `build/libs/sunrise_time-1.0.2.jar`를 생성합니다. [자동 빌드](.github/workflows/build.yml)는 성공 시 산출물을 보관합니다.

- Java 17에서 가상 2027년 1월 1일 KST 07:40 목표 틱 도달 계산 오차 0ms. API 관측값이나 화면 측정치가 아닙니다. 자정·연말·윤일·일출·일몰·한낮, 첫 계절 4종과 각 121개 경계, 주기 변경과 저장 복원, 키 누락·통신 실패 모의·캐시 손상·좌표 변경을 검사합니다.
- Forge 47.4.0 전용 서버에서 TEST 자료로 이전 버전의 4일 → 7일 → 정상 종료 → 재시작 후 7일과 다음 전환 시각 유지 → 4일 복원을 확인했습니다. 잘못된 intervalTicks와 0일 거부, 키 누락 처리, /season get 초겨울·초봄 일치, 두 규칙의 원래 true 및 false 복구도 확인했습니다.
- 비활성 중 /time set 240000 및 480000 적용 후 다시 활성화하여 월드 10일과 20일을 각각 보존했습니다. 오버월드·네더·엔드에서 같은 일수가 조회됐습니다. 화로 철 주괴 생성, 양조기 어색한 물약 생성과 속도 효과 잔여 시간 감소를 확인했습니다. 콘솔 명령은 틱 경계에 걸칠 수 있어 정밀한 소요 시간 측정은 별도입니다.
- 서버에서 Mojang 공개 키 요청 실패가 기록됐습니다. 온라인 인증 및 플레이어 접속은 검증하지 않았습니다. 추가 검증 절차는 백업 월드 복제본에서 두 명이 같은 하늘과 SeasonHud를 확인한 뒤 동시 수면·기상과 리스폰, 재접속·차원 복귀·저TPS·무인 후 재시작을 비교하는 것입니다. 변경 전후 /time query day, /time query gametime, 달 위상과 화로·양조·발효·효과 지속 시간을 기록합니다. 실제 계절별 제한 작물과 눈의 적설·해빙을 같은 위치에서 비교합니다. 새해 운영 전 반드시 실제 자료와 두 클라이언트의 지평선 표시를 대조하세요.
