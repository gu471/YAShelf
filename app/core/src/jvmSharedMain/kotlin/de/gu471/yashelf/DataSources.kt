package de.gu471.yashelf

import de.gu471.yashelf.collection.books.BookData

/** Data source per collection; without an entry you type the data in by hand. */
fun dataSource(s: CollectionType): DataSource? = when (s.secretKey) {
    "buecher" -> BookData()
    else -> null
}
