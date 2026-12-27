package de.mm20.launcher2.ui.assistant

import de.mm20.launcher2.ui.launcher.SharedLauncherActivity

class AssistantActivity: SharedLauncherActivity(LauncherActivityMode.Assistant) {
    /** The next time starts with a new search. After a lock this one stays. */
    override fun onStop() {
        super.onStop()
        if (!leftByLock && !isChangingConfigurations) finish()
    }
}
