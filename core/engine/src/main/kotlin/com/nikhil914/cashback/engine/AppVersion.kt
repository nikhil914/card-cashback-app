package com.nikhil914.cashback.engine

/** A published release as the update check sees it. */
data class ReleaseInfo(
    val tag: String,
    val draft: Boolean,
    val prerelease: Boolean,
    val apkUrl: String?,
)

object AppVersion {
    /** Numeric parts of a version or tag: "v1.2.3" and "V1.02" give [1, 2, 3] and [1, 2]. Null when there are none. */
    fun parts(version: String): List<Int>? {
        val core = version.trim().removePrefix("v").removePrefix("V").substringBefore('-').substringBefore('+')
        val nums = core.split('.').map { it.toIntOrNull() ?: return null }
        return nums.takeIf { it.isNotEmpty() }
    }

    /** Compares two versions part by part; missing parts count as 0. */
    fun compare(a: String, b: String): Int {
        val pa = parts(a) ?: return if (parts(b) == null) 0 else -1
        val pb = parts(b) ?: return 1
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val c = (pa.getOrElse(i) { 0 }).compareTo(pb.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }

    /** The newest full release with an APK attached that is newer than [current], if any. */
    fun newer(current: String, releases: List<ReleaseInfo>): ReleaseInfo? =
        releases.asSequence()
            .filter { !it.draft && !it.prerelease && it.apkUrl != null && parts(it.tag) != null }
            .maxWithOrNull { a, b -> compare(a.tag, b.tag) }
            ?.takeIf { compare(it.tag, current) > 0 }
}
