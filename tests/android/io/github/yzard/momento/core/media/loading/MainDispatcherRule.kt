package io.github.yzard.momento.core.media.loading

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.ExternalResource

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule : ExternalResource() {
    override fun before() = Dispatchers.setMain(Dispatchers.Unconfined)
    override fun after() = Dispatchers.resetMain()
}
