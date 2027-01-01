package de.gu471.yashelf.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.gu471.yashelf.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger

/** [Source] on top of [Store] and [DataSource]; for Linux and Android. Covers: immutable files `<key>-<prüfsumme>.jpg`. */
class StoreSource(val store: Store, private val cover: File, private val data: DataSource? = dataSource(store.collection),
                     private val today: () -> String = { java.time.LocalDate.now().toString() }) : Source {
    init { store.language?.let(Language::choose) }   // before anything else that builds texts
    override var library by mutableStateOf(store.load()); private set
    override var statusMessage by mutableStateOf(problemMessage()); private set
    private fun problemMessage() = store.problems.takeIf { it.isNotEmpty() }?.let { (if (store.locked) tr("App veraltet, Eingabe gesperrt. ") else "") + tr("Nicht gelesen: ") + it.joinToString("; ") }

    override var networkNoticeOpen by mutableStateOf(store.collection.fromNetwork && !store.isRead("netz")); private set
    override fun networkNoticeSeen() { certain { store.markRead("netz") }; networkNoticeOpen = false }

    override var language by mutableStateOf(store.language); private set
    override fun setLanguage(languageCode: String?) = certain { store.language = languageCode; language = languageCode; Language.choose(languageCode); statusMessage = problemMessage() }

    private fun certain(f: () -> Unit): String? = try { f(); null } catch (e: Exception) { e.printStackTrace(); e.message ?: e.toString() }
    override fun assign(id: String, fieldValues: Map<Field, String>) = certain { library = store.assign(fieldValues.map { Triple(id, it.key.secretKey, it.value) }) }
    override fun createGenre(name: String) = certain { library = store.assign(listOf(Triple(collection.genreList, name.trim(), "ja"))) }
    override fun deleteEntry(id: String) = certain { library = store.assign(listOf(Triple(id, DELETED, "ja"))) }
    override val todayDate get() = today()
    override fun reload() { library = store.load(); statusMessage = problemMessage() }
    override suspend fun setCover(id: String, picture: ByteArray?) = setPicture(id, picture, Field.COVER, id)
    override suspend fun setTextPhoto(id: String, picture: ByteArray) = setPicture(id, picture, Field.TEXT_PHOTO, "$id-text")
    private suspend fun setPicture(id: String, picture: ByteArray?, field: Field, name: String): String? = try {
        assign(id, if (picture == null) mapOf(field to "", Field.SEARCHED to "") else mapOf(field to withContext(Dispatchers.IO) { savePicture(name, picture) }))
    } catch (e: java.io.IOException) { e.printStackTrace(); e.message ?: e.toString() }
    override suspend fun picture(file: String): ByteArray? = withContext(Dispatchers.IO) { File(cover, File(file).name).takeIf { it.isFile }?.readBytes() }

    private fun savePicture(id: String, d: ByteArray): String {
        val name = "$id-" + MessageDigest.getInstance("SHA-256").digest(d).take(4).joinToString("") { "%02x".format(it) } + if (d[0] == 0x89.toByte()) ".png" else ".jpg"
        val target = File(cover, name); if (target.exists()) return name
        if (!cover.isDirectory && !cover.mkdirs()) throw java.io.IOException(tr("Ordner {0} nicht anlegbar", cover))
        val tmp = File(cover, ".$name.tmp"); tmp.outputStream().use { it.write(d); it.fd.sync() }
        if (!tmp.renameTo(target)) { tmp.delete(); throw java.io.IOException(tr("Umbenennen nach {0} fehlgeschlagen", target)) }
        return name
    }

    override fun markReceived(id: String) = assign(id, mapOf(Field.WISH to "", Field.ADDED to today()))
    private fun alreadyThere(e: Item) = if (e.wish) tr("Steht auf deiner Wunschliste: {0}", collection.name(e)) else tr("Schon vorhanden: {0}", collection.name(e))

    override suspend fun createEntry(number: String, wish: Boolean): Source.ActionResult {
        val kind = collection.number.name; val nr = collection.parseNumber(number) ?: return Source.ActionResult(tr("„{0}“ ist keine gültige {1}.", number, kind))
        library.all.firstOrNull { collection.number(it) == nr }?.let { return Source.ActionResult(alreadyThere(it), it.id) }
        val id = collection.entryId(nr)
        // first secure the number, then search: without network or on abort the item is still recorded
        certain { store.createEntry(listOf(Item(id, mapOf(collection.number to nr, Field.ADDED to today(), Field.WISH to if (wish) "ja" else "")))); library = store.library() }?.let { return Source.ActionResult(tr("Nicht gespeichert: {0}", it)) }
        val errorText = completeOne(library.all.first { it.id == id }).errorText
        val b = library.all.firstOrNull { it.id == id }; val title = b?.title.orEmpty()
        if (b != null && Listing.duplicate(library.sameListing(b), b, collection) != null) return Source.ActionResult(tr("Angelegt: {0}. Steht auch ohne {1} in der App: öffnen und zusammenführen.", title, kind), id, duplicate = true)
        // the same work on the respective other list: only say so, move nothing
        if (b != null && title.isNotEmpty() && Listing.otherEdition(if (wish) library.items else library.wishes, b, collection) != null)
            return Source.ActionResult(if (wish) tr("Vorgemerkt: {0}. Eine andere Ausgabe hast du schon.", title) else tr("Angelegt: {0}. Eine andere Ausgabe steht auf deiner Wunschliste.", title), id, duplicate = true)
        return Source.ActionResult(when { title.isNotEmpty() -> if (wish) tr("Vorgemerkt: {0}", title) else tr("Angelegt: {0}", title); errorText != null -> tr("{0} gespeichert, aber keine Verbindung ({1}). Später „Fehlendes laden“.", kind, errorText)
            data == null -> tr("{0} gespeichert. Bitte von Hand ausfüllen.", kind); else -> tr("{0} gespeichert, aber keine Quelle kennt sie. Bitte von Hand ausfüllen.", kind) }, id)
    }

    override suspend fun createWithoutNumber(item: Item, anyway: Boolean): Source.ActionResult {
        if (item.title.isBlank()) return Source.ActionResult(tr("Der Titel darf nicht leer sein."))
        val present = library.all.firstOrNull { it.id == item.id } ?: Listing.otherEdition(library.all, item, collection)
        if (present != null && !anyway) return Source.ActionResult(alreadyThere(present), present.id, duplicate = true)
        val isTaken = library.all.map { it.id }.toSet()
        val id = if (item.id !in isTaken) item.id else (2..99).map { "${item.id}-$it" }.first { it !in isTaken }
        certain { store.createEntry(listOf(Item(id, item.fieldValues + (Field.ADDED to today())))); library = store.library() }?.let { return Source.ActionResult(tr("Nicht gespeichert: {0}", it)) }
        return Source.ActionResult(tr("Angelegt: {0}", item.title), id)
    }

    override var lastOne by mutableStateOf(store.lastOne); private set
    override suspend fun install(plan: Importplan, kind: String) = certain { try { store.install(plan.new, plan.changes, plan.genreList) { new -> LastBatch(kind, today(), new, plan.changes.size) } } finally { library = store.library(); lastOne = store.lastOne } }
    override fun reverts() = store.reverts()
    override suspend fun revert() = certain { try { store.revert() } finally { library = store.library(); lastOne = store.lastOne } }
    override fun restore(id: String) = certain { library = store.assign(listOf(Triple(id, DELETED, ""))) }

    override suspend fun backfillNumber(id: String, number: String): Source.ActionResult {
        val kind = collection.number.name; val nr = collection.parseNumber(number) ?: return Source.ActionResult(tr("„{0}“ ist keine gültige {1}.", number, kind))
        library.all.firstOrNull { collection.number(it) == nr }?.let { return Source.ActionResult(tr("Diese {0} hat schon: {1}", kind, it.title.ifEmpty { nr }), it.id, duplicate = true) }
        val b = library.all.firstOrNull { it.id == id } ?: return Source.ActionResult(tr("{0} nicht gefunden", collection.singular)); val new = Item(collection.entryId(nr), b.fieldValues + (collection.number to nr) - Field.SEARCHED)
        certain { store.relocate(new, id); library = store.library() }?.let { return Source.ActionResult(tr("Nicht gespeichert: {0}", it)) }
        return Source.ActionResult("", new.id)
    }
    override fun mergeItems(keep: String, removed: String): String? { val a = library.all.firstOrNull { it.id == keep }; val b = library.all.firstOrNull { it.id == removed }
        if (a == null || b == null || a.id == b.id) return tr("{0} nicht gefunden", collection.singular)
        return certain { store.relocate(collection.mergedInto(a, b), b.id); library = store.library() } }

    override suspend fun lookUp(number: String) = withContext(Dispatchers.IO) { data?.searchFor(number, withPicture = false, withBlurb = false)?.item?.takeIf { it.title.isNotEmpty() } }

    override suspend fun editions(title: String, person: String) = withContext(Dispatchers.IO) { data?.editions(title, person) ?: DataSource.Editions(emptyList()) }.let { a -> DataSource.Editions(a.hits.map { Listing.harmonizeSeries(library.all, it) }, a.errorText) }

    private class Completed(val fields: Set<Field> = emptySet(), val errorText: String? = null, val throttled: Boolean = false)

    /** Only searches for what is missing. [queryParams] = false: don't ask the national library (throttled), only fetch a cover. */
    private suspend fun completeOne(b: Item, queryParams: Boolean = true): Completed = if (data == null) Completed() else try {
        val f = withContext(Dispatchers.IO) { data.searchFor(collection.number(b), withPicture = b.cover.isEmpty(), withDetails = queryParams && collection.detailsMissing(b), withBlurb = b.description.isEmpty()) }
        // State as of now, not from before loading: what was entered in the meantime stays
        val old = library.all.firstOrNull { it.id == b.id }
        if (old == null) Completed() else {
            val picture = f.picture?.takeIf { old.cover.isEmpty() }?.let { withContext(Dispatchers.IO) { savePicture(b.id, it) } }
            val onFound = Listing.harmonizeSeries(library.all, f.item); val new = collection.completedWith(old, if (picture != null) onFound.including(Field.COVER, picture) else onFound)
            // Only a complete, trouble-free search counts as "searched"; otherwise the entry stays marked for next time
            val finished = queryParams && f.errorText.isEmpty() && collection.missing(new).isNotEmpty()
            val fieldValues = collection.fields.filter { new[it] != old[it] }.associateWith { new[it] } + if (finished && old.wanted != today()) mapOf(Field.SEARCHED to today()) else emptyMap()
            val errorText = if (fieldValues.isEmpty()) null else assign(b.id, fieldValues)?.let { tr("nicht gespeichert: {0}", it) }
            Completed(if (errorText == null) fieldValues.keys else emptySet(), errorText ?: f.errorText.firstOrNull(), f.throttled)
        }
    } catch (e: java.io.IOException) { e.printStackTrace(); Completed(errorText = e.message ?: e.toString()) }

    override suspend fun enrich(ids: List<String>, progressCallback: (Int, Int) -> Unit): Source.ActionResult = coroutineScope {
        val finished = AtomicInteger(); val threshold = Semaphore(2); val throttled = java.util.concurrent.atomic.AtomicBoolean()
        val opened = library.all.filter { it.id in ids && collection.completable(it) }
        if (opened.isEmpty()) return@coroutineScope Source.ActionResult(tr("Es fehlt nichts."))
        progressCallback(0, opened.size)
        val finds = opened.map { b -> async { threshold.withPermit {
            // after the first refusal don't keep knocking, otherwise the block lasts longer
            val e = if (throttled.get() && collection.detailsMissing(b)) completeOne(b, false).let { Completed(it.fields, it.errorText ?: "gedrosselt", true) } else completeOne(b)
            if (e.throttled) throttled.set(true)
            progressCallback(finished.incrementAndGet(), opened.size); e } } }.awaitAll()
        fun count(f: Field) = finds.count { f in it.fields }
        val errorText = finds.mapNotNull { it.errorText }.sortedBy { it == "gedrosselt" }
        Source.ActionResult(tr("{0} Beschreibungen, {1} Cover und {2} Genres ergänzt ({3} {4} geprüft).", count(Field.DESCRIPTION), count(Field.COVER), count(Field.GENRES), opened.size, collection.plural) +
            if (errorText.isEmpty()) "" else " " + tr("Bei {0} gab es Fehler ({1}).", errorText.size, tr(errorText.first())))
    }
}
