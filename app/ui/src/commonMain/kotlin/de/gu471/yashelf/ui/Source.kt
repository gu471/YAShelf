package de.gu471.yashelf.ui

import de.gu471.yashelf.*

/** The UI's access to data and network. Functions with text as result: error message, null = saved. */
interface Source {
    /** The collection currently shown. */
    val collection: CollectionType get() = library.collection
    val library: Library
    /** Permanent notice (unreadable files, locked). */
    val statusMessage: String?
    /** Has the notice about content from the network not been clicked away yet? */
    val networkNoticeOpen: Boolean get() = false
    fun networkNoticeSeen() {}
    /** Chosen UI language as a code; null = same as the device. */
    val language: String? get() = null
    fun setLanguage(languageCode: String?): String? = null
    /** Today's date, YYYY-MM-DD. */
    val todayDate: String
    fun assign(id: String, fieldValues: Map<Field, String>): String?
    fun createGenre(name: String): String?
    fun deleteEntry(id: String): String?
    /** Own image as cover (null = remove cover; "Load missing data" then fetches the one from the network again). */
    suspend fun setCover(id: String, picture: ByteArray?): String?
    /** Store a photo of the description for text recognition on the computer. */
    suspend fun setTextPhoto(id: String, picture: ByteArray): String?
    /** Re-read files, e.g. after a sync. */
    fun reload()
    suspend fun picture(file: String): ByteArray?
    /** Create a new entry for the number (ISBN …), data and cover from the network. */
    suspend fun createEntry(number: String, wish: Boolean = false): ActionResult
    /** The wish has arrived: it moves from the wishlist to the owned items. Only happens at the press of a button, never when scanning. */
    fun markReceived(id: String): String? = assign(id, mapOf(Field.WISH to ""))
    /** Only look up, save nothing; null = not found or no network. */
    suspend fun lookUp(number: String): Item?
    /** Search by title and person when no source knows the number; saves nothing. */
    suspend fun editions(title: String, person: String): DataSource.Editions = DataSource.Editions(emptyList())
    /** Fill empty fields and missing covers from the network; [progressCallback] gets (done, total). */
    suspend fun enrich(ids: List<String>, progressCallback: (Int, Int) -> Unit): ActionResult
    /** Create an entry without a number. If title and person already exist, nothing happens ([ActionResult.duplicate]), except with [anyway]. */
    suspend fun createWithoutNumber(item: Item, anyway: Boolean = false): ActionResult = ActionResult("")
    /** An entry without a number gets one and moves to its id for that ([ActionResult.id]). This does not fetch anything from the network yet. If another one already has this number: [ActionResult.duplicate] with its id, nothing changed. */
    suspend fun backfillNumber(id: String, number: String): ActionResult = ActionResult("")
    /** Save many entries at once, all or nothing. [kind] as in [LastBatch]; afterwards it is the [lastOne]. */
    suspend fun install(plan: Importplan, kind: String = "import"): String? = null
    /** What can be undone with [revert]. */
    val lastOne: LastBatch? get() = null
    fun reverts(): List<Revert> = emptyList()
    suspend fun revert(): String? = null
    /** Show deleted items again, see [Library.deleted]. */
    fun restore(id: String): String? = null
    /** See [mergedInto]; [removed] is deleted. */
    fun mergeItems(keep: String, removed: String): String? = null
    /** [duplicate]: the same item is already there, with a different number or without one. */
    data class ActionResult(val statusMessage: String, val id: String? = null, val duplicate: Boolean = false)
}
