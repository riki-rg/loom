package dev.loom.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import dev.loom.core.MusicProfile
import dev.loom.core.Store
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LoomViewModelProfileTest {
    @Test fun incompleteProfileCannotFinishOnboarding() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("loom", 0).edit().clear().apply()
        Store(app).onboardingRequired = true
        val vm = LoomViewModel(app)

        vm.saveProfile(MusicProfile(genres = listOf("Pop")))

        assertTrue(vm.state.value.onboardingRequired)
        assertTrue(!vm.state.value.profileComplete)
    }
}
