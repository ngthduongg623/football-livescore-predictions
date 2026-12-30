# Đối chiếu từng ca hồi quy ngày 29/12/2026

Mốc 001 gồm 107 ca. Cột 002 đánh dấu 55 ca bổ sung, gồm cả hồi quy tài khoản.
Maven dùng tên lớp và từng phương thức từ Surefire, Failsafe, đối chiếu với
mvBefore.log và mã kiểm thử 001. Vitest dùng bốn tệp gốc và báo cáo JSON.
Playwright đối chiếu tên ca trong e2eBefore.log với e2e6.log. Ca list latency
từng lỗi ở lượt đầu trước Phase 1 đã đạt ở lượt này. Node dùng hai ca hạn mức
của Free. Tách riêng các bước đo tải, kiểm tra cấu hình và đổi mode.

| Mốc | Bộ thử | Ca kiểm thử | Kết quả |
|---|---|---|---|
| 002 | JUnit | account.AuthLoggingTest.onlyFourConcurrentHashes | Đạt |
| 002 | JUnit | account.AuthLoggingTest.redactedIndicators(CapturedOutput) | Đạt |
| 002 | JUnit | account.CredentialPolicyTest.boundaries | Đạt |
| 001 | JUnit | api.ApiContractTest.returnsMetadataAndSafeErrors | Đạt |
| 001 | JUnit | ingestion.CoverageTest.separatesPenalties | Đạt |
| 001 | JUnit | ingestion.CoverageTest.readsPagesInOrderAndStopsAtQuota | Đạt |
| 001 | JUnit | ingestion.CoverageTest.relegationSecondLegKeepsMatchGoals | Đạt |
| 001 | JUnit | ingestion.CoverageTest.validatesEverySeason | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[1] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[2] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[3] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[4] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[5] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[6] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[7] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[8] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[9] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[10] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[11] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[12] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[13] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[14] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[15] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[16] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[17] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[18] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[19] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[20] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[21] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[22] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[23] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[24] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[25] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[26] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[27] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[28] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[29] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[30] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[31] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[32] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[33] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.explainsFailureForEachPair(String, String)[34] | Đạt |
| 001 | JUnit | ingestion.CoverageTest.keepsZeroAndTriesAnotherFixture | Đạt |
| 001 | JUnit | ingestion.CoverageTest.writesSuccessAndFailureReports(Path) | Đạt |
| 001 | JUnit | ingestion.CoverageTest.listsAllMissingShotFields | Đạt |
| 001 | JUnit | ingestion.SyncSchedulerTest.realOnly | Đạt |
| 001 | JUnit | ingestion.SyncSchedulerTest.progressAcrossBudgetsAndIsolateLocalErrors | Đạt |
| 001 | JUnit | ingestion.SyncSchedulerTest.budgetOrderAndIntervals | Đạt |
| 001 | JUnit | ingestion.SyncSchedulerTest.accessFailureSuspendsOtherJobs | Đạt |
| 001 | JUnit | matches.FormTest.cannotInferMissingResult | Đạt |
| 001 | JUnit | matches.FormTest.shortSample | Đạt |
| 001 | JUnit | matches.FormTest.newestFive | Đạt |
| 001 | JUnit | simulation.SimulationContractTest.statisticsFollowTheConfirmedFrame | Đạt |
| 001 | JUnit | simulation.SimulationContractTest.replay | Đạt |
| 001 | JUnit | simulation.SimulationContractTest.invalidQueries | Đạt |
| 002 | IT | account.LoginContractIT.lifecycle | Đạt |
| 002 | IT | account.MailWorkerIT.leasesAndConsumption | Đạt |
| 002 | IT | account.RateLimitIT.limits | Đạt |
| 002 | IT | account.RecoveryContractIT.neutralAndSingleUse | Đạt |
| 002 | IT | account.RegistrationContractIT.ownerChoosesPasswordOnlyWhenVerifying | Đạt |
| 002 | IT | account.ResetRaceIT.resetWinsOverWaitingOperations | Đạt |
| 002 | IT | account.ResetRaceIT.expiredVerificationCannotSetPassword | Đạt |
| 001 | IT | catalog.CatalogIT.profiles | Đạt |
| 001 | IT | DatabaseIT.restartPreservesSchemaAndFixture | Đạt |
| 002 | IT | favorites.ConcurrentSelectionIT.lastCommitWinsForOneItem | Đạt |
| 002 | IT | favorites.ConcurrentSelectionIT.independentCommits | Đạt |
| 002 | IT | favorites.FavoriteScheduleIT.indirectSelectionAndDates | Đạt |
| 002 | IT | favorites.FavoritesContractIT.summaryAndMissingSource | Đạt |
| 002 | IT | favorites.SelectionContractIT.onlyOwnerCanWrite | Đạt |
| 001 | IT | ingestion.ImportIT.catalogRollsForwardAndKeepsLastGoodSnapshot | Đạt |
| 001 | IT | ingestion.ImportIT.onlyCompleteCurrentRunCanPublish | Đạt |
| 001 | IT | ingestion.ImportIT.resumeAcrossBatchRestarts | Đạt |
| 001 | IT | ingestion.RecoveryIT.interruptedImportAndRestart(CapturedOutput) | Đạt |
| 001 | IT | ingestion.RecoveryIT.deniedQuotaAndPlan(CapturedOutput) | Đạt |
| 001 | IT | matches.MatchDetailIT.detailAndImport | Đạt |
| 001 | IT | matches.ScheduleIT.localCalendarAndPublication | Đạt |
| 002 | IT | security.JwtSessionIT.validateEveryClaimAndSession | Đạt |
| 002 | IT | security.ProductionPolicyIT.rejectUnsafeOriginAndDevelopmentKeys | Đạt |
| 002 | IT | security.ProductionPolicyIT.secureCookies | Đạt |
| 002 | IT | security.ProductionPolicyIT.overlapAndRetirement | Đạt |
| 002 | IT | security.PublicRoutesIT.emptyPublicationStillHealthy | Đạt |
| 002 | IT | security.PublicRoutesIT.publicAccess | Đạt |
| 002 | IT | security.PublicRoutesIT.coverageHasNoWebDependencies | Đạt |
| 002 | IT | security.RequestPolicyIT.privatePolicy | Đạt |
| 002 | IT | security.RequestPolicyIT.staleViewCannotLogoutNewSession | Đạt |
| 002 | IT | security.RetentionIT.retentionBoundaries | Đạt |
| 002 | IT | security.RoleMigrationIT.migrateV9SnapshotWithDistinctOwners | Đạt |
| 002 | IT | security.SchemaIT.upgradeAndFreshSchemas | Đạt |
| 002 | IT | security.SessionIsolationIT.sessionOwnerAndRevocation | Đạt |
| 001 | IT | standings.StandingsIT.scopeAndOfficialRanks | Đạt |
| 002 | Vitest | auth.test.jsx · keeps context on cancel and does not auto-submit | Đạt |
| 002 | Vitest | auth.test.jsx · offers resend on failed login without saving | Đạt |
| 001 | Vitest | data-state.test.jsx · keeps stale data, labels demo and offers retry | Đạt |
| 001 | Vitest | data-state.test.jsx · distinguishes loading, empty and an unsupported date | Đạt |
| 001 | Vitest | data-state.test.jsx · late response cannot replace newer data | Đạt |
| 001 | Vitest | data-state.test.jsx · restores filters and scrolls to top if the saved row disappeared | Đạt |
| 002 | Vitest | favorites.test.jsx · guest gets an invitation, no write | Đạt |
| 002 | Vitest | favorites.test.jsx · ignores stale responses and does not replay an offline write | Đạt |
| 002 | Vitest | favorites.test.jsx · keeps keyboard semantics and the confirmed mark during loading and error | Đạt |
| 002 | Vitest | favorites.test.jsx · requires reconciliation on failed writes | Đạt |
| 001 | Vitest | match-card.test.jsx · hides invalid penalties for POSTPONED | Đạt |
| 001 | Vitest | match-card.test.jsx · hides invalid penalties for SCHEDULED | Đạt |
| 001 | Vitest | match-card.test.jsx · keeps final goals separate from the shootout | Đạt |
| 001 | Vitest | match-detail.test.jsx · renders REAL responses without inventing missing numbers or adding revoked goals | Đạt |
| 002 | Vitest | session-privacy.test.jsx · polls session alone and discards a hung response at the original deadline | Đạt |
| 002 | Vitest | session-privacy.test.jsx · expires at the earlier local instant | Đạt |
| 002 | Vitest | session-privacy.test.jsx · clears private state on 401 | Đạt |
| 002 | Vitest | session-privacy.test.jsx · clears private state on network | Đạt |
| 002 | Vitest | session-privacy.test.jsx · masks history and tab changes while confirming again | Đạt |
| 002 | Vitest | session-privacy.test.jsx · never accepts a reply that took more than 30 seconds | Đạt |
| 002 | Vitest | private-api.test.js · renews csrf and binds writes to the displayed session | Đạt |
| 002 | Vitest | private-api.test.js · handles 401 | Đạt |
| 002 | Vitest | private-api.test.js · handles 403 | Đạt |
| 002 | Vitest | private-api.test.js · handles 409 | Đạt |
| 002 | Vitest | private-api.test.js · handles 429 | Đạt |
| 002 | Vitest | private-api.test.js · handles 503 | Đạt |
| 002 | Vitest | private-api.test.js · rejects failed and stale reads | Đạt |
| 002 | Vitest | private-api.test.js · aborts pending work on account change | Đạt |
| 001 | Vitest | simulation.test.js · applies corrections once and ignores other runs, versions and delayed responses | Đạt |
| 001 | Vitest | simulation.test.js · warns offline immediately and clears only with a fresh confirmation | Đạt |
| 001 | Vitest | simulation.test.js · filters only playing periods, breaks and shootouts | Đạt |
| 002 | Playwright | accessibility.spec.js · keyboard invitation keeps scroll and public data on session error | Đạt |
| 001 | Playwright | accessibility.spec.js · keyboard skip, retry, filter, detail and return | Đạt |
| 001 | Playwright | accessibility.spec.js · live score names both teams and does not steal focus | Đạt |
| 001 | Playwright | accessibility.spec.js · keyboard standings, team, search and transfer on a narrow phone | Đạt |
| 001 | Playwright | match-detail.spec.js · match detail and return via link | Đạt |
| 001 | Playwright | match-detail.spec.js · match detail and return via back | Đạt |
| 001 | Playwright | match-detail.spec.js · match detail and return via removed | Đạt |
| 001 | Playwright | match-detail.spec.js · simulation exposes the same statistics table | Đạt |
| 001 | Playwright | profiles.spec.js · namesakes, transfer, back to search | Đạt |
| 001 | Playwright | profiles.spec.js · standings to team, match and squad | Đạt |
| 001 | Playwright | profiles.spec.js · shared lowercase term opens league and scheduled match in the chosen season | Đạt |
| 001 | Playwright | profiles.spec.js · team league link and Back retain group B | Đạt |
| 001 | Playwright | profiles.spec.js · form and squad restore the selected link | Đạt |
| 001 | Playwright | profiles.spec.js · pagination survives navigation to a team | Đạt |
| 001 | Playwright | profiles.spec.js · missing squad preserves team form and fixtures until recovery | Đạt |
| 001 | Playwright | schedule.spec.js · schedule, filter and recover outside the two seasons | Đạt |
| 001 | Playwright | schedule.spec.js · retry a failed publication and navigate to the previous season | Đạt |
| 001 | Playwright | simulation.spec.js · list latency | Đạt |
| 001 | Playwright | simulation.spec.js · detail latency | Đạt |
| 001 | Playwright | simulation.spec.js · offline, duplicate, stale and recovery | Đạt |
| 001 | Playwright | simulation.spec.js · missing session and obsolete version require choosing again | Đạt |
| 001 | Playwright | simulation.spec.js · late network failure after correction list | Đạt |
| 001 | Playwright | simulation.spec.js · late network failure after correction detail | Đạt |
| 001 | Playwright | simulation.spec.js · list position link | Đạt |
| 001 | Playwright | simulation.spec.js · list position back | Đạt |
| 001 | Playwright | simulation.spec.js · list position removed | Đạt |
| 001 | Playwright | simulation.spec.js · list position restart | Đạt |
| 001 | Playwright | standings.spec.js · official ties, deduction and switching scope | Đạt |
| 001 | Playwright | standings.spec.js · a failed refresh keeps the last confirmed table visible | Đạt |
| 001 | Playwright | standings.spec.js · late table cannot replace a newer selection | Đạt |
| 001 | Playwright | standings.spec.js · previous season from filtered calendar preserves selection and position | Đạt |
| 001 | Playwright | standings.spec.js · same league on the same day keeps separate season links | Đạt |
| 001 | Playwright | standings.spec.js · retired team stays ranked without a broken link until replacement is confirmed | Đạt |
| 002 | Playwright | account-context.spec.js · failed login preserves the filtered schedule and focus | Đạt |
| 002 | Playwright | account.spec.js · account via Mailpit and Shell | Đạt |
| 002 | Playwright | favorites.spec.js · guest cannot read or change either selection | Đạt |
| 002 | Playwright | favorites.spec.js · two devices, eight changes and context | Đạt |
| 002 | Playwright | privacy.spec.js · ten account changes, history, stale tab and unowned choices | Đạt |
| 002 | Playwright | privacy.spec.js · remote reset masks all four pages within 30 seconds even on stalled verification | Đạt |
| 001 | Node | quota and cached responses survive restart | Đạt |
| 001 | Node | blocked last player page does not prevent independent imports or publish an incomplete squad | Đạt |

## Phase 7 — các ca bổ sung

Ngày 29/12/2026, chạy lại 162 ca trên và 9 ca dưới đây. Tổng 171 ca đạt.
Hai ca Playwright tài khoản và đồng bộ đã có từ Phase 6 được mở rộng
trực tiếp, không tính trùng. Phép đo SC-003 cũng dùng lại ca hiện có.
Kết quả chi tiết và các phép kiểm tra riêng xem [biên bản](acceptance.md).

| Mốc | Bộ thử | Ca kiểm thử | Kết quả |
|---|---|---|---|
| 002 | JUnit | account.ClientAddressTest.onlyAcceptsLiteralFromTrustedPeer | Đạt |
| 002 | JUnit IT | account.MailWorkerIT.workersCompeteAndRecoverFromInterruptedDelivery | Đạt |
| 002 | Vitest | client-ip.test.js · only accepts one canonical upstream address from the pinned ingress | Đạt |
| 002 | Vitest | session-privacy.test.jsx · keeps logout masked during delayed csrf | Đạt |
| 002 | Vitest | session-privacy.test.jsx · keeps logout masked during delayed logout | Đạt |
| 002 | Vitest | session-privacy.test.jsx · offers a masked retry bound to the original session after a network error | Đạt |
| 002 | Playwright | privacy.spec.js · HTML headers prevent framing of account actions | Đạt |
| 002 | Playwright | privacy.spec.js · delayed logout stays private on tab return | Đạt |
| 002 | Playwright | privacy.spec.js · offline while awaiting PUT and DELETE requires reconciliation | Đạt |

## Phase 8 — kiểm thử bổ sung ngày 29/12/2026

Đối chiếu 171 ca cũ và 5 ca bổ sung, tổng cộng 176 ca đạt. Ca đồng bộ
hai thiết bị được mở rộng trực tiếp, không cộng thêm vào tổng số. Playwright
đạt 43 ca ở lượt chính và 2 ca ở lượt kiểm tra lại, gồm ca điều hướng
bằng bàn phím sau khi chờ đối chiếu và ca hai lần đọc vẫn không khớp.
Đã đối chiếu tên 45 ca Playwright đạt với đủ 42 tên của Phase 7.

| Mốc | Bộ thử | Ca kiểm thử | Kết quả |
|---|---|---|---|
| 002 | IT | account.RegistrationContractIT.duplicateVerifiedRegistrationReachesRepositoryWithoutChangingOwner | Đạt |
| 002 | Node | only actual peer counters are accepted, even with equal totals | Đạt |
| 002 | Playwright | privacy.spec.js · late logout response cannot clear the next account in another tab | Đạt |
| 002 | Playwright | favorites.spec.js · persistent mismatch blocks writes until explicit retry | Đạt |
| 002 | Playwright | account.spec.js · duplicate verified registration with available mail quota | Đạt |
