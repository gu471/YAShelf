package de.gu471.yashelf

/** One action for many entries: add [value] to a list or remove it; for yes/no fields, set or clear. */
class BulkAction(val field: Field, val adding: Boolean, val value: String = "") {
    /** What changes on [e]; empty = already fine. */
    fun expanded(e: Item): Map<Field, String> {
        val new = if (field.kind == Kind.LIST) (if (adding) e.listing(field) + value else e.listing(field) - value).distinct().joinedText() else if (adding) "yes" else ""
        return if (new == e[field]) emptyMap() else mapOf(field to new) }
}

/** All actions one after another; empty = everything on [e] is already fine. */
fun List<BulkAction>.expanded(e: Item): Map<Field, String> { val new = fold(e) { x, h -> h.expanded(x).entries.fold(x) { y, (f, w) -> y.including(f, w) } }; return map { it.field }.distinct().filter { new[it] != e[it] }.associateWith { new[it] } }

/** Adds [h] and replaces whatever contradicts it: "Read" and "Unread", adding and removing the same tag. */
fun List<BulkAction>.including(h: BulkAction) = filterNot { it.field == h.field && it.value == h.value } + h

/** Replace tag or genre [old] with [new] everywhere, null = remove; if [new] already exists, the two become one. Applies to wishes too. */
fun renameValue(b: Library, field: Field, old: String, new: String?): Importplan {
    val l = b.all.filter { old in it.listing(field) }.map { e -> e to mapOf(field to e.listing(field).mapNotNull { if (it == old) new else it }.distinct().joinedText()) }
    return Importplan(emptyList(), l, 0, emptyList(), emptyList(), if (field == Field.GENRES) listOfNotNull(old to false, new?.let { it to true }).toMap() else emptyMap())
}

/** The last change to many entries on this device, as long as it can be undone. [kind]: "import" or "viele". */
data class LastBatch(val kind: String, val tag: String, val new: Int, val changed: Int)

/** One value from the last large change. [field]: key; [DELETED] = newly created. [keep]: set differently or already deleted since then, is not undone. */
data class Revert(val id: String, val field: String, val before: String, val current: String, val keep: Boolean)
