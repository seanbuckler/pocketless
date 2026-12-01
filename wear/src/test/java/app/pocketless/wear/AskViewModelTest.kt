package app.pocketless.wear

import app.pocketless.protocol.AskResponse
import app.pocketless.protocol.ErrorCode
import app.pocketless.protocol.Role
import app.pocketless.protocol.Turn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AskViewModelTest {

    private val sent = mutableListOf<List<Turn>>()
    private var nextResponse: AskResponse = AskResponse.Success("Yes.")
    private val asker = Asker { turns -> sent += turns; nextResponse }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun answersAndKeepsContextForFollowUps() {
        val vm = AskViewModel(asker)
        vm.ask("  Is Mars red?  ")
        assertEquals(AskUiState.Answered("Is Mars red?", "Yes."), vm.state.value)

        nextResponse = AskResponse.Success("Iron oxide.")
        vm.ask("Why?")
        assertEquals(listOf(Role.USER, Role.ASSISTANT, Role.USER), sent.last().map { it.role })
        assertEquals(4, vm.history().size)
    }

    @Test
    fun failureDropsTheUnansweredQuestionAndRetryResends() {
        val vm = AskViewModel(asker)
        nextResponse = AskResponse.Failure(ErrorCode.PHONE_UNREACHABLE, "Can't reach your phone.")
        vm.ask("Hello?")
        assertEquals(AskUiState.Failed("Hello?", "Can't reach your phone."), vm.state.value)
        assertEquals(0, vm.history().size)

        nextResponse = AskResponse.Success("Hi!")
        vm.retry()
        assertEquals(AskUiState.Answered("Hello?", "Hi!"), vm.state.value)
        assertEquals(listOf(Turn(Role.USER, "Hello?")), sent.last())
    }

    @Test
    fun blankInputIgnored() {
        val vm = AskViewModel(asker)
        vm.ask("   ")
        assertEquals(AskUiState.Idle, vm.state.value)
        assertEquals(0, sent.size)
    }

    @Test
    fun newConversationForgetsEverything() {
        val vm = AskViewModel(asker)
        vm.ask("One")
        vm.newConversation()
        assertEquals(AskUiState.Idle, vm.state.value)
        assertEquals(0, vm.history().size)
    }
}
