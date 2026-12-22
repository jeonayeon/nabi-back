# 나비 토스페이먼츠 테스트 결제 인수 안내

## 활성화 전

승인된 테스트 환경에 한해 진행한다. 공유 DB에 연결된 앱에서 카드 등록이나 구매를 누르면 테스트 환경에서도 회원의 카드·결제·이용권·크레딧 데이터가 바뀐다. 외부 PG 호출 승인과 DB 변경 승인을 모두 확인한다. 자동결제 실행기는 등록하지 않았다.

1. DBA가 `docs/sql/toss-test-review.sql`의 조회부로 실제 타입, 키, 상태값 제약, 중복 여부 및 상품을 확인한다. FK 양쪽의 정수형 부호와 크기가 같아야 한다. 기존 인덱스와 중복되는 명령은 제외한다. 상태값 제약이 호환되지 않으면 적용을 중단하고 별도 검토한다.
2. 승인 후 백업하고 결제 쓰기가 없는 시간에 검토한 DDL만 수동 적용한다. MariaDB DDL은 롤백으로 되돌릴 수 없다. 회원과 주문에 대한 기존 FK를 삭제하지 않는다. 결제 대기 및 실패 단계에서 회원 이용권 ID만 NULL을 허용한다. nullable 변경, 주문번호·지급기간·멱등키 유일성 및 대기 조회 인덱스, 고객·인증 요청 테이블을 확인한다. 자동 DDL은 사용하지 않는다.
3. 무료 2,000C와 프리미엄 월 10,000C, 1개월 19,800원, 6개월 108,000원, 12개월 198,000원을 대조한다. 비활성 BASIC은 그대로 둔다. 장기 상품이 없을 때만 별도 승인 후 `docs/sql/premium-periods-review.sql`을 검토한다. 마지막 줄이 ROLLBACK인 검토본이다. 기존 비활성 상품도 덮어쓰지 않는다.
4. 팀원마다 Git에서 제외된 src/main/resources/application.properties를 맞춘다. 토스 설정을 생략하면 새 결제 기능만 차단된다. 기존 DB 등 공통 서비스 환경 설정은 계속 필요하다.

```properties
spring.jpa.hibernate.ddl-auto=none
payment.toss.secret-key=${TOSS_SECRET_KEY:}
payment.toss.base-url=https://api.tosspayments.com
payment.toss.mode=TEST
```

5. 결제 담당자만 STS Run Configurations의 Environment에서 TOSS_SECRET_KEY, TOSS_TEST_MEMBER_IDS(쉼표로 구분한 내부 회원 ID), TOSS_BILLING_ENCRYPTION_KEY(32바이트 난수를 표준 Base64로 인코딩)를 설정한다. 암호화 키는 PG 키와 별도로 비밀 저장소에 보관한다. 같은 테스트 카드 데이터를 읽는 서버는 동일한 암호화 키와 테스트 상점 설정을 사용한다. 임의 교체하면 기존 키를 복호화할 수 없다.
6. 토스 개발자센터에서 자동결제 테스트를 지원하는 동일 상점의 API 개별 연동 테스트 키 쌍을 확인한다. 프론트의 기존 .env.development.local에는 VITE_TOSS_CLIENT_KEY만 사용한다. 테스트 접두사는 각각 test_ck_, test_sk_이다. 변경 후 Vite와 해당 백엔드를 재시작한다. 키와 인증 URL은 화면 공유, 로그, 캡처, Git에 남기지 않는다. 프록시에서도 카드 인증 반환 경로의 쿼리와 본문을 기록하지 않는다.

## API

기존 JWT 인증을 사용한다. 신규 회원용 경로는 /api/membership/payment/toss 아래에 있다.

| 메서드와 경로 | 요청 | 응답 |
|---|---|---|
| GET /availability | 없음 | enabled |
| POST /registrations | 없음 | requestId, customerKey |
| POST /registrations/{requestId} | customerKey, authKey | cardId |
| PUT /cards/{cardId}/default | 없음 | 빈 응답 |
| DELETE /cards/{cardId} | 없음 | 빈 응답 |
| POST /orders | membershipId, cardId, amount, paymentAgreed, termsAgreed, idempotencyKey(UUID v4) | 주문 내역 |
| POST /orders/{historyId}/reconcile | 없음 | 확인한 주문 내역 |
| POST /orders/{historyId}/cancel | 없음 | 원 결제 내역 |

amount는 사용자가 본 총액을 비교하기 위한 값이다. 실제 승인 요청에는 DB 상품 총액을 쓴다. 주문 내역은 historyId, orderNo, status, type, membershipName, durationMonths, periodStart, periodEnd, amount, payType, testPayment, actualAmount, cardName, cardLast, paidAt 등을 포함한다. 민감한 결제 식별자와 카드 토큰은 반환하지 않는다.

기존 /api/membership/payment/cards, /history, /history/{historyId} 조회를 유지한다. /api/membership/plans, /current, /change-period, /cancel은 상품, 이용권, 변경 예약, 해지에 사용한다. 기존 가상 승인 /api/membership/payment/test는 제거했다. 관리자 GET /admin/toss-test-orders는 관리자 권한으로 최근 토스 테스트 주문 100건만 별도 조회한다. 외부 집계가 있다면 TEST와 TOSS_TEST를 매출에서 제외해야 한다.

## 승인 후 수동 검증

- PG 연결 전 별도 테스트 DB에서 키 미설정, 허용 목록 밖 회원, 비활성 상품을 확인한다. 승인 없이 운영·공유 데이터로 테스트하지 않는다.
- 지정한 무료 회원으로 /mypage/payment에서 새 테스트 카드를 등록한다. 공식 등록창에서 지원하는 수단만 사용한다. 테스트 인증은 실제 휴대폰 본인인증을 증명하지 않는다. 취소, 오류, 성공을 구분한다. 등록만으로 이용권이 생기면 안 된다.
- 카드 2개를 등록하고 기본 카드 변경과 사용 중인 카드 삭제 제한을 확인한다. 삭제는 나비에서 암호문을 폐기하고 삭제 일시를 남기는 로컬 처리다. PG의 빌링키 삭제 요청은 보내지 않는다.
- /membership에서 각 기간을 별도 계정으로 선택해 /checkout에서 카드, 월 환산액, 총액, 동의, 다음 예정일을 확인한다. 승인 후 개발자센터 테스트 내역과 동일 주문번호·금액을 대조한다. 실제 청구 0원, 프리미엄 배지, 10,000C 한 달분, 관리자 테스트 주문 구분을 확인한다.
- 기간 변경은 예약 저장만 수행한다. 다음 결제일에 실행하는 수동 갱신 진입점은 MembershipPaymentService.renew이다. 지정 회원의 유효한 갱신 대상만 한국 시간 예정일 당일 예정 시각 이후 처리한다. 실행은 별도 승인 대상이다. 구독 해지는 예약과 다음 결제를 중단하되 만료일까지 이용권을 유지한다.
- 결제 전 무료 잔액과 지급 기간을 기록한 계정에서 첫 지급 기간 중 미사용 결제를 전액 취소한다. 토스 취소 결과, 기존 무료 잔액과 기간, 배지 및 권한 회수, 이력 보존을 확인한다. 다음 달로 넘어간 경우 이전 달 잔액은 이월되지 않는다. USE 이력이 있거나 첫 기간이 끝난 계정에서는 취소가 거부돼야 한다.
- 시간 초과와 DB 반영 실패 시 새 결제를 보내지 않는다. /mypage/payment의 승인 확인 또는 취소 결과 확인으로 원 주문을 조회한다. 결과 미확정 시 PENDING을 유지한다. 미확정 취소 중에는 해당 회원의 크레딧 차감을 보류한다. PG에 주문이 계속 없거나 데이터 불일치가 지속되면 관리자가 토스 테스트 거래와 원 주문을 대조한다. 임의 승인·실패 변경은 금지한다.
- 빌링키 발급은 일회성이다. 발급 직후 카드 저장에 실패하면 카드 목록을 확인하고 PG 측 미연결 키 처리 여부를 확인한 뒤 새 등록 요청을 사용한다. 동일 authKey를 재사용하지 않는다.

## 공식 문서

[등록창](https://docs.tosspayments.com/guides/v2/billing/integration) · [자동결제](https://docs.tosspayments.com/guides/v2/billing) · [테스트 환경](https://docs.tosspayments.com/guides/v2/get-started/environment) · [키](https://docs.tosspayments.com/reference/using-api/api-keys) · [API](https://docs.tosspayments.com/reference) · [오류](https://docs.tosspayments.com/reference/error-codes)
