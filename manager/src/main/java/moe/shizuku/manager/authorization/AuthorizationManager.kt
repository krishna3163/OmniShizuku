package moe.shizuku.manager.authorization

import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.DeadObjectException
import android.os.Parcel
import android.os.RemoteException
import moe.shizuku.manager.BuildConfig
import moe.shizuku.manager.Manifest
import moe.shizuku.manager.utils.Logger.LOGGER
import moe.shizuku.manager.utils.ShizukuSystemApis
import rikka.shizuku.server.ServerConstants
import rikka.parcelablelist.ParcelableListSlice
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuProvider
import java.util.*

object AuthorizationManager {

    private const val FLAG_ALLOWED = 1 shl 1
    private const val FLAG_DENIED = 1 shl 2
    private const val MASK_PERMISSION = FLAG_ALLOWED or FLAG_DENIED

    internal fun isBinderDead(t: Throwable): Boolean {
        var cur: Throwable? = t
        while (cur != null) {
            if (cur is DeadObjectException || cur is RemoteException) return true
            cur = cur.cause
        }
        return false
    }

    private fun safePingBinder(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    private fun getApplications(userId: Int): List<PackageInfo> {
        val binder = runCatching { Shizuku.getBinder() }.getOrNull() ?: return emptyList()
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken("moe.shizuku.server.IShizukuService")
            data.writeInt(userId)
            binder.transact(ServerConstants.BINDER_TRANSACTION_getApplications, data, reply, 0)
            reply.readException()
            @Suppress("UNCHECKED_CAST")
            (ParcelableListSlice.CREATOR.createFromParcel(reply) as? ParcelableListSlice<PackageInfo>)?.list ?: emptyList()
        } catch (e: DeadObjectException) {
            LOGGER.w(e, "getApplications: binder died")
            emptyList()
        } catch (e: RemoteException) {
            LOGGER.w(e, "getApplications: remote exception")
            emptyList()
        } catch (e: Throwable) {
            if (isBinderDead(e)) {
                LOGGER.w(e, "getApplications: binder dead")
                emptyList()
            } else {
                throw RuntimeException(e)
            }
        } finally {
            reply.recycle()
            data.recycle()
        }
    }

    fun getPackages(exclude: List<String> = emptyList()): List<PackageInfo> {
        if (!safePingBinder()) return emptyList()
        val packages: MutableList<PackageInfo> = ArrayList()
        val preV11OrLegacy = try {
            Shizuku.isPreV11() || (Shizuku.getVersion() == 11 && Shizuku.getServerPatchVersion() < 3)
        } catch (e: Throwable) {
            if (isBinderDead(e) || e is IllegalStateException) {
                LOGGER.w(e, "getPackages: binder unavailable")
                return emptyList()
            }
            throw e
        }
        if (preV11OrLegacy) {
            val allPackages: MutableList<PackageInfo> = ArrayList()
            for (user in ShizukuSystemApis.getUsers(useCache = false)) {
                try {
                    allPackages.addAll(ShizukuSystemApis.getInstalledPackages((PackageManager.GET_META_DATA or PackageManager.GET_PERMISSIONS).toLong(), user.id))
                } catch (e: Throwable) {
                    LOGGER.w(e, "getInstalledPackages")
                }
            }
            for (pi in allPackages) {
                if (pi.packageName in exclude || BuildConfig.APPLICATION_ID == pi.packageName) continue
                if (pi.applicationInfo?.metaData?.getBoolean("moe.shizuku.client.V3_SUPPORT") != true) continue
                if (pi.requestedPermissions?.contains(Manifest.permission.API_V23) != true
                    && pi.requestedPermissions?.contains(ShizukuProvider.PERMISSION) != true
                ) continue

                packages.add(pi)
            }
        } else {
            packages.addAll(getApplications(-1).filter { it.packageName !in exclude })
        }
        return packages
    }

    // Tracks UIDs granted for this session only (one-time)
    private val sessionGrantedUids = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()

    fun isOneTime(uid: Int): Boolean {
        return sessionGrantedUids.contains(uid)
    }

    fun markOneTime(uid: Int, onetime: Boolean) {
        if (onetime) {
            sessionGrantedUids.add(uid)
        } else {
            sessionGrantedUids.remove(uid)
        }
    }

    fun granted(packageName: String, uid: Int): Boolean {
        if (sessionGrantedUids.contains(uid)) return true
        if (!safePingBinder()) return false
        return try {
            if (Shizuku.isPreV11()) {
                ShizukuSystemApis.checkPermission(ShizukuProvider.PERMISSION, packageName, uid / 100000) == PackageManager.PERMISSION_GRANTED
            } else {
                (Shizuku.getFlagsForUid(uid, MASK_PERMISSION) and FLAG_ALLOWED) == FLAG_ALLOWED
            }
        } catch (e: SecurityException) {
            throw e
        } catch (e: Throwable) {
            if (isBinderDead(e) || e is IllegalStateException) {
                LOGGER.w(e, "granted: binder unavailable for %s", packageName)
                false
            } else {
                throw e
            }
        }
    }

    fun grant(packageName: String, uid: Int): Boolean {
        sessionGrantedUids.remove(uid)
        if (!safePingBinder()) return false
        return try {
            if (Shizuku.isPreV11()) {
                ShizukuSystemApis.grantRuntimePermission(packageName, ShizukuProvider.PERMISSION, uid / 100000)
            } else {
                Shizuku.updateFlagsForUid(uid, MASK_PERMISSION, FLAG_ALLOWED)
            }
            true
        } catch (e: SecurityException) {
            throw e
        } catch (e: Throwable) {
            if (isBinderDead(e) || e is IllegalStateException) {
                LOGGER.w(e, "grant: binder unavailable for %s", packageName)
                false
            } else {
                throw e
            }
        }
    }

    fun revoke(packageName: String, uid: Int): Boolean {
        sessionGrantedUids.remove(uid)
        if (!safePingBinder()) return false
        return try {
            if (Shizuku.isPreV11()) {
                ShizukuSystemApis.revokeRuntimePermission(packageName, ShizukuProvider.PERMISSION, uid / 100000)
            } else {
                Shizuku.updateFlagsForUid(uid, MASK_PERMISSION, 0)
            }
            true
        } catch (e: SecurityException) {
            throw e
        } catch (e: Throwable) {
            if (isBinderDead(e) || e is IllegalStateException) {
                LOGGER.w(e, "revoke: binder unavailable for %s", packageName)
                false
            } else {
                throw e
            }
        }
    }
}
