package com.hwt.teacher.util

import java.util.UUID

object Ids {
    fun new(): String = UUID.randomUUID().toString()
}

object DateUtil {
    // SimpleDateFormat 非线程安全：按线程隔离（UI 主线程与备份 IO 线程会并发调用）
    private val DATE_FMT = object : ThreadLocal<java.text.SimpleDateFormat>() {
        override fun initialValue() = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.CHINA).apply { isLenient = false }
    }
    private val MONTH_DAY_FMT = object : ThreadLocal<java.text.SimpleDateFormat>() {
        override fun initialValue() = java.text.SimpleDateFormat("MM月dd日", java.util.Locale.CHINA)
    }
    private val MONTH_DAY_SLASH_FMT = object : ThreadLocal<java.text.SimpleDateFormat>() {
        override fun initialValue() = java.text.SimpleDateFormat("MM/dd", java.util.Locale.CHINA)
    }
    private val STAMP_FMT = object : ThreadLocal<java.text.SimpleDateFormat>() {
        override fun initialValue() = java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA)
    }
    private val BACKUP_FMT = object : ThreadLocal<java.text.SimpleDateFormat>() {
        override fun initialValue() = java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.CHINA)
    }
    private val ISO_FMT = object : ThreadLocal<java.text.SimpleDateFormat>() {
        override fun initialValue() = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", java.util.Locale.CHINA)
    }

    fun today(): String = DATE_FMT.get()!!.format(java.util.Date())

    fun isValidDate(dateStr: String): Boolean = runCatching {
        DATE_FMT.get()!!.parse(dateStr.trim()) != null && dateStr.trim().length == 10
    }.getOrDefault(false)

    fun monthDay(dateStr: String): String = try {
        MONTH_DAY_FMT.get()!!.format(DATE_FMT.get()!!.parse(dateStr)!!)
    } catch (e: Exception) { dateStr }

    fun monthDaySlash(dateStr: String): String = try {
        MONTH_DAY_SLASH_FMT.get()!!.format(DATE_FMT.get()!!.parse(dateStr)!!)
    } catch (e: Exception) { dateStr }

    fun nowStamp(): String = STAMP_FMT.get()!!.format(java.util.Date())

    fun stamp(epoch: Long?): String = epoch?.let { STAMP_FMT.get()!!.format(java.util.Date(it)) } ?: "—"

    fun backupName(): String = "hwt-backup-${BACKUP_FMT.get()!!.format(java.util.Date())}.json"

    fun toIso(epoch: Long?): String? = epoch?.let { ISO_FMT.get()!!.format(java.util.Date(it)) }

    fun fromIso(iso: String?): Long? = try {
        iso?.let { ISO_FMT.get()!!.parse(it)?.time }
    } catch (e: Exception) { null }
}
