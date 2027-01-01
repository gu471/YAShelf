package de.gu471.yashelf.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.gu471.yashelf.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Result of the online search; [item] null = not found or no network. */
internal class LookedUp(val item: Item?)
/** One round of "Check in store"; survives opening an entry. Nothing is saved. */
internal class ShopJob(kind: CollectionType) {
    val batchScanner = BatchScanner(read = kind::parseNumber); val numbers = mutableStateListOf<String>(); val foundMap = mutableStateMapOf<String, LookedUp>()
    val start = kotlin.time.TimeSource.Monotonic.markNow()
}

/** Scan without creating anything: do I have this already? Another edition (different number) is recognized too, which needs the network. */
@Composable internal fun ShopPage(job: ShopJob, uiScope: CoroutineScope, source: Source, back: () -> Unit, openAction: (String) -> Unit) {
    val kind = source.collection; val device = LocalDevice.current; val f = LocalPalette.current
    Header(tr("Do I have this already?"), back)
    NumberCamera(kind, tr("Check in store")) { code ->
        job.batchScanner.seen(code, job.start.elapsedNow().inWholeMilliseconds) { false }?.let { (nr, _) ->
            val present = source.library.items.any { source.collection.number(it) == nr }; device.feedback(!present); job.numbers.remove(nr); job.numbers.add(0, nr)
            if (!present && job.foundMap[nr]?.item == null) { job.foundMap.remove(nr); uiScope.launch { job.foundMap[nr] = LookedUp(source.lookUp(nr)) } }
        } }
    Label(tr("This only checks. Nothing is saved unless you tap it."), Modifier.padding(vertical = 12.dp), 14, tint = f.muted)
    var errorText by remember { mutableStateOf<String?>(null) }; errorText?.let { Label(tr("Not saved: {0}", it), isBold = true, tint = f.accent) }
    val state = rememberLazyListState(); LaunchedEffect(job.numbers.firstOrNull()) { if (job.numbers.isNotEmpty()) state.scrollToItem(0) }
    LazyColumn(Modifier.testTag("store-list"), state) { items(job.numbers, { it }) { nr ->
        val ownItem = source.library.all.firstOrNull { source.collection.number(it) == nr }; val network = job.foundMap[nr]
        val edition = if (ownItem == null) network?.item?.let { Listing.otherEdition(source.library.items, it, kind) ?: Listing.otherEdition(source.library.wishes, it, kind) } else null; val b = ownItem ?: edition
        Row(Modifier.fillMaxWidth().testTag("store-$nr").clickable(enabled = b != null) { b?.let { openAction(it.id) } }.padding(vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Cover(b?.cover.orEmpty(), b?.title ?: network?.item?.title ?: "?", 48.dp)
            Column(Modifier.weight(1f)) {
                Label(when { ownItem?.wish == true -> tr("On your wish list"); edition?.wish == true -> tr("On your wish list, another edition"); ownItem != null -> if (ownItem.lentTo.isEmpty()) tr("You have this") else tr("You have it, lent to {0}", ownItem.lentTo); edition != null -> tr("You have this in another edition"); network == null -> tr("You do not have this edition, looking for others …")
                    network.item == null -> tr("You do not have this {0}", kind.number.name); else -> tr("You do not have this yet") }, Modifier.testTag("verdict-$nr"), 18, true, if (b != null) f.accent else f.text)
                Label(b?.title ?: network?.item?.title ?: "${kind.number.name} $nr", rows = 2)
                val extraInfo = when { b != null -> listOf(kind.peopleField(b).joinToString(", "), kind.statusFlag?.let { if (kind.done(b)) it.yesLabel else it.noLabel }.orEmpty().lowercase(), edition?.lentTo?.takeIf { it.isNotEmpty() }?.let { tr("lent to {0}", it) }.orEmpty()).filter { it.isNotEmpty() }.joinToString(" · ")
                    network != null && network.item == null -> tr("Title not found or no connection; other editions were not checked."); else -> network?.item?.let(kind::peopleField)?.joinToString(", ").orEmpty() }
                if (extraInfo.isNotEmpty()) Label(extraInfo, large = 14, tint = f.muted, rows = 2)
                if (ownItem?.wish == true) Chip(tr("I have it now"), true, "store-received-$nr") { errorText = source.markReceived(ownItem.id) }
                else if (b == null && network != null) Chip(tr("Put on wish list"), key = "store-wish-$nr") { uiScope.launch { source.createEntry(nr, true).let { if (it.id == null) errorText = it.statusMessage } } }
            }
        }
        EdgeLine()
    } }
}
