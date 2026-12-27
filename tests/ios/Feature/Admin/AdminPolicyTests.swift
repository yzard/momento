import Foundation
import Testing
@testable import Momento

struct AdminPolicyTests {
    @Test func connectionStatusIsIndependentOfIdleQueues() throws {
        let payload = """
        {"tasks":[],"faceGroups":0,"schedules":[],"llmBackendStatus":"disconnected",
         "deduplicate":{"status":"idle","ensembledMedia":0,"processedMedia":0,"candidateComparisons":0,
         "clustersCreated":0,"jobs":{"queued":0,"submitting":0,"submitted":0,"completed":0,"failed":0,"cancelled":0}}}
        """
        let response = try JSONDecoder().decode(AiStatusResponse.self, from: Data(payload.utf8))
        #expect(response.llmBackendStatus == "disconnected")
        #expect(response.deduplicate.status == "idle")
    }

    @Test func failureLogResizesFromLastHeightWithinBounds() {
        let expanded = AdminPolicy.logHeight(112, translation: 300)
        #expect(expanded == 412)
        #expect(AdminPolicy.logHeight(expanded, translation: -100) == 312)
        #expect(AdminPolicy.logHeight(expanded, translation: -500) == 80)
        #expect(AdminPolicy.logHeight(expanded, translation: 1500) == 1200)
    }

    @Test func protectsCurrentAndReservedUsers() {
        var user = APIClientTests.session().user
        #expect(!AdminPolicy.canChangeRole(user, currentUserId: user.id))
        #expect(!AdminPolicy.canDeactivateOrDelete(user, currentUserId: user.id))
        #expect(AdminPolicy.canDeactivateOrDelete(user, currentUserId: 99))
        user.isReserved = true
        #expect(AdminPolicy.canChangeRole(user, currentUserId: 99))
        #expect(!AdminPolicy.canDeactivateOrDelete(user, currentUserId: 99))
    }
    @Test func validatesFiveIndependentCronFields() {
        #expect(AdminPolicy.validCron(["0", "2", "*", "*", "*"]))
        #expect(!AdminPolicy.validCron(["0", "2", "*", "*"]))
        #expect(!AdminPolicy.validCron(["0", "", "*", "*", "*"]))
        #expect(!AdminPolicy.validCron(["0 1", "2", "*", "*", "*"]))
    }
    @Test func activeStatesPreventCleaning() {
        for state in ["queued", "submitting", "submitted", "running", "cancelling"] { #expect(AdminPolicy.activeAI(state)) }
        for state in ["idle", "completed", "failed", "cancelled"] { #expect(!AdminPolicy.activeAI(state)) }
    }
}
