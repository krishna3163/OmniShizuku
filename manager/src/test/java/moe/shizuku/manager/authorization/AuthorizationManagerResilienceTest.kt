package moe.shizuku.manager.authorization

import android.os.DeadObjectException
import android.os.RemoteException
import moe.shizuku.manager.model.ServiceStatus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthorizationManagerResilienceTest {

    @Test
    fun isBinderDeadDetectsDirectAndWrappedDeadObjectExceptions() {
        assertTrue(AuthorizationManager.isBinderDead(DeadObjectException()))
        assertTrue(AuthorizationManager.isBinderDead(RemoteException("dead")))
        assertTrue(AuthorizationManager.isBinderDead(RuntimeException(DeadObjectException())))
        assertTrue(
            AuthorizationManager.isBinderDead(
                RuntimeException("outer", IllegalStateException(DeadObjectException()))
            )
        )
        assertFalse(AuthorizationManager.isBinderDead(SecurityException("denied")))
        assertFalse(AuthorizationManager.isBinderDead(IllegalArgumentException("bad arg")))
    }

    @Test
    fun serviceStatusIsRunningDoesNotThrowWhenBinderIsUnavailable() {
        val status = ServiceStatus(uid = 0, apiVersion = 13, patchVersion = 6)
        assertFalse(status.isRunning)
    }
}
