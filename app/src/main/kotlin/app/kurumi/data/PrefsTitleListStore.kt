package app.kurumi.data

import android.content.Context
import app.kurumi.core.lists.TitleListSnapshot
import app.kurumi.core.lists.TitleListStore

/** Title lists in the same SharedPreferences slot as before; a pre-sync bare array is converted on first load. */
class PrefsTitleListStore(context: Context) : TitleListStore {
    private val prefs = context.getSharedPreferences("title_lists", Context.MODE_PRIVATE)

    override fun load(): TitleListSnapshot? = prefs.getString(KEY, null)?.let { text ->
        TitleListSnapshot.decode(text).also { if (text.trimStart().startsWith("[")) save(it) }
    }

    override fun save(snapshot: TitleListSnapshot) {
        prefs.edit().putString(KEY, snapshot.encode()).apply()
    }

    private companion object { const val KEY = "titles" }
}
