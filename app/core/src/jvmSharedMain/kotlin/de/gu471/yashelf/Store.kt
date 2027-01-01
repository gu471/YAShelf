package de.gu471.yashelf

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import java.io.File
import java.io.IOException

/**
 * Storage of a device (INTERNALS.md), without encryption:
 * - Journal `localDir/journal-<gerät>.jsonl` (not synced): every input lands here immediately.
 * - Packages `packagesDir/<gerät>-<from>-<upTo>.jsonl` (synced by any program): written from the journal on closing, immutable afterwards.
 *   Each file is written by exactly one device exactly once → no conflict copies.
 */
class Store(localDir: File, private val packagesDir: File, val device: String, private val clock: () -> Long = System::currentTimeMillis) {
    /** Which collection [load], [assign] and [library] return; all are stored in the same files. */
    var collection: CollectionType = COLLECTIONS.first()
    init {
        require(Regex("[a-z0-9]+").matches(device)) { "Device name “$device”: only a–z and 0–9" }
        for (o in listOf(localDir, packagesDir)) if (!o.isDirectory && !o.mkdirs()) throw IOException(tr("cannot create folder {0}", o))
    }
    private val journal = File(localDir, "journal-$device.jsonl")
    private var all: List<Change> = emptyList()
    private var nextSerial = 1L
    /** Files that could not be read during the last [load] (name: reason). */
    var problems: List<String> = emptyList(); private set
    /** A file comes from a newer app version → save nothing until the app is updated. */
    var locked = false; private set

    @Synchronized fun load(): Library {
        val p = mutableListOf<String>(); val a = mutableListOf<Change>(); locked = false
        for (d in packagesDir.listFiles { f -> f.name.endsWith(".jsonl") && !f.name.startsWith(".") }.orEmpty().sortedBy { it.name }) {
            val m = PACKAGE_ID.matchEntire(d.name)
            if (m == null) { p += tr("{0}: unexpected name (conflict copy?)", d.name); continue }
            if (m.groupValues[1] == device) nextSerial = maxOf(nextSerial, m.groupValues[3].toLong() + 1)
            try { a += rows(d.readLines(), d.name) }
            catch (e: OtherFormat) { locked = true; p += "${d.name}: ${e.message}" }
            catch (e: Exception) { p += tr("{0}: not readable ({1})", d.name, e.message?.lineSequence()?.first()) }
        }
        a += readJournal()
        all = a.distinctBy { it.device to it.number }   // Crash between package and emptying the journal
        nextSerial = maxOf(nextSerial, (all.filter { it.device == device }.maxOfOrNull { it.number } ?: 0) + 1)
        problems = p
        return Library.of(all, collection)
    }

    private fun marker(name: String) = File(journal.parentFile, "read-$name")
    /** Each device remembers dismissed notices for itself. */
    fun isRead(name: String) = marker(name).exists()
    /** Language chosen in the app, for this device only; null = same as the device. */
    var language: String? get() = File(journal.parentFile, "language").takeIf { it.isFile }?.readText()?.trim()?.ifEmpty { null }
        set(s) = File(journal.parentFile, "language").writeText(s.orEmpty())
    fun markRead(name: String) { marker(name).createNewFile() }

    /** Set values: (id, field, value). Safely on disk when the function returns; throws otherwise. */
    @Synchronized fun assign(inputs: List<Triple<String, String, String>>): Library {
        check(!locked) { tr("Data from a newer version – please update the app first") }
        val new = inputs.mapIndexed { i, (id, field, value) -> Change(id, field, value, clock(), device, nextSerial + i) }
        if (new.isEmpty()) return Library.of(all, collection)
        val atStart = !journal.exists()
        java.io.FileOutputStream(journal, true).use { o ->
            if (atStart) o.write((HEADER + "\n").encodeToByteArray())
            o.write(new.joinToString("") { row(it) + "\n" }.encodeToByteArray()); o.fd.sync()
        }
        nextSerial += new.size; all = all + new
        return Library.of(all, collection)
    }

    @Synchronized fun library(): Library = Library.of(all, collection)

    /** Save new entries; ids that already exist are skipped. Returns the ones created. */
    fun createEntry(items: List<Item>): List<Item> = install(items, emptyList())

    /** Like [createEntry], plus changes to existing ones; all in one go, so all or nothing. */
    @Synchronized fun install(items: List<Item>, changes: List<Pair<Item, Map<Field, String>>>, genreList: Map<String, Boolean> = emptyMap(), remember: (Int) -> LastBatch? = { null }): List<Item> {
        val present = Library.of(all, collection).all.map { it.id }.toSet()
        val new = items.filter { it.id !in present }.distinctBy { it.id }
        val isKnown = all.map { it.id }.toSet()   // deleted earlier: write empty values too, otherwise old data shows through
        val from = nextSerial
        assign(new.flatMap { b -> listOf(Triple(b.id, DELETED, "")) + (if (collection == COLLECTIONS.first()) emptyList() else listOf(Triple(b.id, COLLECTION, collection.key))) +
            collection.fields.map { it to b[it] }.filter { it.second.isNotEmpty() || b.id in isKnown }.map { Triple(b.id, it.first.key, it.second) } } + changes.flatMap { (e, w) -> w.map { Triple(e.id, it.key.key, it.value) } } + genreList.map { (g, present) -> Triple(collection.genreList, g, if (present) "yes" else "") })
        remember(new.size)?.let { l -> if (nextSerial > from) lastFile.writeText(listOf(from, nextSerial - 1, l.kind, l.tag, l.new, l.changed).joinToString("\t")) }
        return new
    }

    /** Note for this device only: numbers of the last large change. The old values themselves are in the packages. */
    private val lastFile get() = File(journal.parentFile, "last-change.tsv")
    private fun readLast() = lastFile.takeIf { it.isFile }?.readText()?.trim()?.split('\t')?.takeIf { it.size == 6 && listOf(0, 1, 4, 5).all { i -> it[i].toLongOrNull() != null } }
    val lastOne: LastBatch? @Synchronized get() = readLast()?.let { LastBatch(it[2], it[3], it[4].toInt(), it[5].toInt()) }

    /** What [revert] would do, to look at beforehand. */
    @Synchronized fun reverts(): List<Revert> { val z = readLast() ?: return emptyList(); val numbers = z[0].toLong()..z[1].toLong()
        val (mine, others) = all.partition { it.device == device && it.number in numbers }; val current = Library.effective(all)
        // only what is older: later inputs are not "before"
        val je = mine.associateBy { it.id to it.field }; val before = Library.effective(others.filter { a -> je[a.id to a.field]?.let { Library.NEWER.compare(a, it) < 0 } == true })
        val createdIds = mine.filter { it.field == DELETED }.map { it.id }.toSet()
        return createdIds.map { Revert(it, DELETED, "", "", current[it]?.get(DELETED)?.value == "yes") } + mine.filter { it.id !in createdIds }.map { Revert(it.id, it.field,
            before[it.id]?.get(it.field)?.value ?: if (it.id == collection.genreList && it.field in collection.genres) "yes" else "", it.value, current[it.id]?.get(it.field) !== it) } }   // predefined genres exist even without input

    /** Undo the last large change: write old values again, delete newly created ones. Whatever someone else has set in the meantime, also on another device, stays. */
    @Synchronized fun revert() { if (readLast() == null) return
        assign(reverts().filter { !it.keep }.map { Triple(it.id, it.field, if (it.field == DELETED) "yes" else it.before) })
        lastFile.delete() }

    /** Write [target] and delete [removed], in one go. An already existing target only gets what changes: otherwise it would overwrite newer inputs from other devices. */
    @Synchronized fun relocate(target: Item, removed: String) {
        val present = Library.of(all, collection).item(target.id); val existedBefore = all.any { it.id == target.id }
        val header = if (present != null) emptyList() else listOf(Triple(target.id, DELETED, "")) + (if (collection == COLLECTIONS.first()) emptyList() else listOf(Triple(target.id, COLLECTION, collection.key)))
        assign(header + collection.fields.filter { if (present != null) present[it] != target[it] else existedBefore || target[it].isNotEmpty() }.map { Triple(target.id, it.key, target[it]) } + Triple(removed, DELETED, "yes"))
    }

    /** On closing: store the journal as a package. Returns the file name, null = nothing new. */
    @Synchronized fun publish(): String? {
        val listing = readJournal(); if (listing.isEmpty()) return null
        val target = File(packagesDir, "$device-${listing.minOf { it.number }}-${listing.maxOf { it.number }}.jsonl")
        if (!target.exists()) {
            val tmp = File(packagesDir, ".${target.name}.tmp")
            tmp.outputStream().use { it.write((listOf(HEADER) + listing.map(::row)).joinToString("\n", postfix = "\n").encodeToByteArray()); it.fd.sync() }
            if (!tmp.renameTo(target)) { tmp.delete(); throw IOException(tr("renaming to {0} failed", target)) }
        }
        if (!journal.delete()) throw IOException(tr("cannot delete {0}", journal))
        return target.name
    }

    /** A truncated last line (crash in the middle of writing) is removed, everything else must be readable. */
    private fun readJournal(): List<Change> {
        if (!journal.exists()) return emptyList()
        val text = journal.readText()
        if (text.isNotEmpty() && !text.endsWith("\n")) {
            System.err.println("[storage] removed incomplete last line in the journal")
            java.io.RandomAccessFile(journal, "rw").use { it.setLength(text.substringBeforeLast('\n', "").let { s -> if (s.isEmpty()) 0 else s.encodeToByteArray().size + 1 }.toLong()) }
        }
        val z = journal.readLines()
        if (z.isEmpty()) { journal.delete(); return emptyList() }
        return rows(z, journal.name)
    }

    class OtherFormat(text: String) : Exception(text)

    companion object {
        const val FORMAT = 2
        private const val HEADER = """{"format":$FORMAT,"note":"YAShelf: one input per line (item, field, value, time in ms, device, running number)"}"""
        private val PACKAGE_ID = Regex("([a-z0-9]+)-([0-9]+)-([0-9]+)\\.jsonl")

        private fun row(a: Change) = buildJsonObject {
            put("id", a.id); put("field", a.field); put("value", a.value); put("time", a.timestamp); put("device", a.device); put("number", a.number)
        }.toString()

        private fun rows(z: List<String>, name: String): List<Change> {
            val f = z.firstOrNull()?.let { Json.parseToJsonElement(it).jsonObject["format"]?.jsonPrimitive?.long } ?: throw IOException(tr("{0} has no header line", name))
            if (f > FORMAT) throw OtherFormat(tr("format {0}, this app knows {1}", f, FORMAT))
            if (f < FORMAT) throw OtherFormat(tr("Format {0} is out of date, please convert it with convert-format-1.py", f))
            return z.drop(1).filter { it.isNotBlank() }.map { Json.parseToJsonElement(it).jsonObject }.map { o: JsonObject ->
                fun t(k: String) = o.getValue(k).jsonPrimitive
                Change(t("id").content, t("field").content, t("value").content, t("time").long, t("device").content, t("number").long)
            }
        }

        /** Short name for file names: lower case letters and digits only. Don't change it later, the sequence numbers depend on it. */
        fun deviceName(name: String): String =
            name.trim().lowercase().filter { it in 'a'..'z' || it in '0'..'9' }
    }
}
