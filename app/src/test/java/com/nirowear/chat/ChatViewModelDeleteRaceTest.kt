package com.nirowear.chat

import com.nirowear.NiroApplication
import com.nirowear.data.ChatDao
import com.nirowear.data.Conversation
import com.nirowear.data.StoredMessage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class ChatViewModelDeleteRaceTest {
    private fun allocateDummyApp(): NiroApplication {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val field = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }
        val unsafe = field.get(null)
        val allocate = unsafeClass.getMethod("allocateInstance", Class::class.java)
        return allocate.invoke(unsafe, NiroApplication::class.java) as NiroApplication
    }

    private fun createFakeDao(
        conversation: Conversation,
        initialMessages: List<StoredMessage>,
        deleteStarted: CountDownLatch,
        allowDeleteFinish: CountDownLatch,
        writeCalls: AtomicInteger,
    ): ChatDao =
        Proxy.newProxyInstance(
            ChatDao::class.java.classLoader,
            arrayOf(ChatDao::class.java),
        ) { _, method, _ ->
            when (method.name) {
                "recoverInterrupted" -> Unit
                "latestConversation" -> conversation
                "messages" -> flowOf(initialMessages)
                "conversations" -> flowOf(listOf(conversation))
                "deleteConversation" -> {
                    deleteStarted.countDown()
                    allowDeleteFinish.await(5, TimeUnit.SECONDS)
                    Unit
                }
                "admit", "editAndAdmit", "retryAndAdmit", "insertConversation" -> {
                    writeCalls.incrementAndGet()
                    null
                }
                else -> {
                    when (method.returnType) {
                        Flow::class.java -> flowOf(emptyList<Any>())
                        List::class.java -> emptyList<Any>()
                        Int::class.javaPrimitiveType -> 0
                        else -> Unit
                    }
                }
            }
        } as ChatDao

    private fun awaitReady(vm: ChatViewModel) =
        runBlocking {
            val ready =
                ChatViewModel::class.java
                    .getDeclaredField("ready")
                    .apply { isAccessible = true }
                    .get(vm) as CompletableDeferred<*>
            withTimeout(5_000) { ready.await() }
        }

    @Test
    fun generateRejectsConversationWhileDeleteIsInFlight(): Unit =
        runBlocking {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            val deleteStarted = CountDownLatch(1)
            val allowDeleteFinish = CountDownLatch(1)
            val writeCalls = AtomicInteger(0)
            val conversation = Conversation(id = "c-race", title = "Race chat", updatedAt = 100L)
            val messages = listOf(StoredMessage(id = 1L, conversationId = "c-race", role = "USER", rawContent = "Hi"))
            val dao = createFakeDao(conversation, messages, deleteStarted, allowDeleteFinish, writeCalls)
            val vm = ChatViewModel(allocateDummyApp(), scope, dao)
            try {
                awaitReady(vm)
                withTimeout(5_000) { vm.state.first { it.conversationId == "c-race" } }

                vm.deleteConversation("c-race")
                assertTrue("Expected deleteConversation to start", deleteStarted.await(5, TimeUnit.SECONDS))
                assertTrue("c-race" in vm.deletingIds.value)

                assertFalse("send() must reject deleting conversation", vm.send("Follow-up"))
                assertFalse("edit() must reject deleting conversation", vm.edit(1L, "Edited"))
                vm.retry()

                assertFalse(vm.state.value.generating)
                assertEquals(0, writeCalls.get())

                allowDeleteFinish.countDown()
                withTimeout(5_000) { vm.deletingIds.first { it.isEmpty() } }
                withTimeout(5_000) { vm.state.first { it.conversationId == null } }
                Unit
            } finally {
                allowDeleteFinish.countDown()
                scope.cancel()
            }
        }

    @Test
    fun deleteConversationCancelsActiveGenerationBeforeResettingState(): Unit =
        runBlocking {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            val deleteStarted = CountDownLatch(1)
            val allowDeleteFinish = CountDownLatch(1)
            val writeCalls = AtomicInteger(0)
            val conversation = Conversation(id = "c-active", title = "Active chat", updatedAt = 100L)
            val messages = listOf(StoredMessage(id = 1L, conversationId = "c-active", role = "USER", rawContent = "Hi"))
            val dao = createFakeDao(conversation, messages, deleteStarted, allowDeleteFinish, writeCalls)
            val vm = ChatViewModel(allocateDummyApp(), scope, dao)
            try {
                awaitReady(vm)
                withTimeout(5_000) { vm.state.first { it.conversationId == "c-active" } }

                vm.deleteConversation("c-active")
                assertTrue("Expected deleteConversation to start", deleteStarted.await(5, TimeUnit.SECONDS))

                val activeJob = scope.launch { delay(60_000L) }
                val generationField =
                    ChatViewModel::class.java
                        .getDeclaredField("generation")
                        .apply { isAccessible = true }
                generationField.set(vm, activeJob)

                allowDeleteFinish.countDown()
                withTimeout(5_000) { vm.deletingIds.first { it.isEmpty() } }
                withTimeout(5_000) { vm.state.first { it.conversationId == null } }

                assertTrue("Active generation must be cancelled by deleteConversation", activeJob.isCancelled)
                assertNull("generation reference must be cleared", generationField.get(vm))
                assertFalse(vm.state.value.generating)
                assertFalse(vm.state.value.interrupted)
                assertNull(vm.state.value.error)
                assertTrue(vm.messages.value.isEmpty())
            } finally {
                allowDeleteFinish.countDown()
                scope.cancel()
            }
        }
}
