package com.zad.muslim.data

import android.content.Context

/**
 * مستودع المحتوى في أندرويد: نفس الاستعلامات المشتركة (shared: ContentRepo.kt) فوق SQLiteDatabase نفسه،
 * فلا يتغير شيء في الشاشات التي تستخدم Repo(ctx).
 */
class Repo(private val ctx: Context) : ContentRepo(
    contentDb = { AndroidSqlDb(ContentDb.get(ctx)) },
    ibnKathirDb = { ContentDb.ibnKathir(ctx)?.let { AndroidSqlDb(it) } },
)
