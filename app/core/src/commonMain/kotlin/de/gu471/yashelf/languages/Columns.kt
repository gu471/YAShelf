package de.gu471.yashelf.languages

/**
 * Column names of other apps' tables for the CSV import, per language `field=name|name`. Upper and lower case, accents and punctuation don't matter.
 * Our own column names of all UI languages are added automatically and are missing here. If a name exists in several languages
 * (French "Note" = rating, Italian = annotation), the language in which the table has the most columns applies.
 * A new language = one paragraph here; the app does not need to be translated for that.
 */
internal val COLUMNS: Map<String, String> = mapOf(
    // English with the names from Goodreads, StoryGraph, Openreads and LibraryThing
    "en" to """
        title=book title|name; subtitle=sub title; authors=author|author name|author s|primary author|additional authors|secondary author|secondary authors|writer
        series=series name|series title|book series; volume=vol|volume number|series number|number in series|series index|book number
        description=description|summary|synopsis; note=notes|note|review|my review|private notes|comment|comments|private comment
        publisher=publishing house|publisher name; published=year published|publication year|published year|publication date|date published|published date|published at|release date|year
        pages=page count|number of pages|num pages|no of pages; translators=translator|translators|translated by
        rating=my rating|star rating|stars|user rating; isbn=isbn13|isbn 13|isbn10|isbn 10|isbns|isbn uid|isbn number|ean|barcode
        read=finished|is read|already read; readstatus=status|read status|reading status|exclusive shelf|collections|shelf
        language=languages|book language; format=binding|book format|media|media type; added=date added|added on|added at|entry date|date entered|created
        genres=genre|category|categories; tags=tag|bookshelves|labels|keywords; wish=wishlist|wish list|searched
        lentto=loaned to|lent out to|borrower|borrowed by; lentsince=loaned on|lent date|loan date; owned=owned|owned copies|own; removed=deleted""",
    "de" to """
        title=buchtitel|name; authors=autor|autorin|autor in|autoren innen|autorinnen|verfasser|verfasserin|schriftsteller|urheber; series=serie|buchreihe|reihentitel|serientitel; volume=bandnummer|nr|nummer|teil|folge|bd
        description=beschreibung|inhalt|inhaltsangabe|zusammenfassung; note=anmerkung|anmerkungen|notiz|notizen|bemerkung|bemerkungen|kommentar|rezension|meine rezension
        publisher=verleger|verlagsname; published=erscheinungsjahr|erscheinungsdatum|jahr|veröffentlicht|erschienen am|veröffentlichungsdatum; pages=seitenzahl|seitenanzahl|anzahl seiten|umfang
        translators=übersetzer|übersetzerin|übersetzt von; rating=meine bewertung|sterne|wertung; isbn=isbn nummer|isbn nr|strichcode; readstatus=status|regal; language=buchsprache; format=einband|einbandart|bindung|ausgabe
        added=hinzugefügt am|aufgenommen|erfasst|erfasst am|eingetragen am; genres=genre|kategorie|kategorien|gattung; tags=tag|schlagwort|schlagwörter|stichwort|stichwörter|etiketten
        wish=wunschliste|wunschbuch; lentto=ausgeliehen an|verborgt an|entliehen von; lentsince=verliehen seit|ausgeliehen am|verliehen|ausgeliehen seit; owned=besitz|im besitz|vorhanden; removed=gelöscht""",
    "fr" to """
        title=titre|titre du livre; subtitle=sous titre; authors=auteur|auteurs|auteur s|autrice|auteure|écrivain; series=série|cycle|saga; volume=tome|volume|numéro|n|tome n
        description=description|résumé|synopsis|quatrième de couverture; note=notes|commentaire|commentaires|remarque|remarques|critique|mon avis|avis; publisher=éditeur|maison d édition|éditions
        published=année|date de parution|date de publication|année de publication|année de parution|parution|publié; pages=pages|nombre de pages|nb pages|nb de pages; translators=traducteur|traductrice|traducteurs|traduction|traduit par
        rating=note|ma note|évaluation|étoiles; read=lu|déjà lu; readstatus=statut|état de lecture|statut de lecture|étagère; language=langue; format=format|reliure; added=ajouté|ajouté le|date d ajout
        genres=genre|genres|catégorie|catégories; tags=étiquettes|étiquette|mots clés|mot clé; wish=souhait|liste de souhaits|liste d envies; lentto=prêté à|emprunteur; lentsince=prêté le|date de prêt; owned=possédé""",
    "es" to """
        title=título|titulo del libro; subtitle=subtítulo; authors=autor|autora|autores|autor a|escritor; series=serie|saga|colección; volume=volumen|tomo|número|vol|número en la serie
        description=descripción|sinopsis|resumen; note=notas|nota|comentario|comentarios|reseña|mi reseña|observaciones; publisher=editorial|editor; published=año|año de publicación|fecha de publicación|publicado
        pages=páginas|número de páginas|n páginas; translators=traductor|traductora|traductores|traducción; rating=valoración|calificación|puntuación|mi calificación|estrellas; read=leído|leídos
        readstatus=estado|estado de lectura|estante|estantería; language=idioma|lengua; format=formato|encuadernación; added=añadido|agregado|fecha de alta|fecha añadido|fecha agregado; genres=género|géneros|categoría|categorías
        tags=etiquetas|etiqueta|palabras clave; wish=deseo|deseado|lista de deseos; lentto=prestado a; lentsince=prestado el|fecha de préstamo; owned=en propiedad""",
    "it" to """
        title=titolo|titolo del libro; subtitle=sottotitolo; authors=autore|autrice|autori|autore i|scrittore; series=serie|collana|saga|ciclo; volume=volume|numero|vol|numero nella serie
        description=descrizione|trama|sinossi|riassunto; note=note|nota|commento|commenti|recensione|la mia recensione; publisher=editore|casa editrice; published=anno|anno di pubblicazione|data di pubblicazione|pubblicato
        pages=pagine|numero di pagine|n pagine; translators=traduttore|traduttrice|traduttori|traduzione; rating=valutazione|voto|il mio voto|stelle; read=letto|letti; readstatus=stato|stato di lettura|scaffale
        language=lingua; format=formato|rilegatura; added=aggiunto|aggiunto il|data di aggiunta|data aggiunta; genres=genere|generi|categoria|categorie; tags=etichette|etichetta|parole chiave
        wish=desiderio|lista dei desideri; lentto=prestato a; lentsince=prestato il|data prestito; owned=posseduto""",
    "pt" to """
        title=título|título do livro; subtitle=subtítulo; authors=autor|autora|autores|autor a|escritor; series=série|coleção|colecção|saga; volume=volume|tomo|número|vol|número na série
        description=descrição|sinopse|resumo; note=notas|anotações|comentário|comentários|resenha|minha resenha|observações; publisher=editora|editor; published=ano|ano de publicação|data de publicação|publicado
        pages=páginas|número de páginas|n de páginas; translators=tradutor|tradutora|tradutores|tradução; rating=avaliação|classificação|nota|minha avaliação|estrelas; read=lido|lidos
        readstatus=estado|status|estado de leitura|status de leitura|estante|prateleira; language=idioma|língua; format=formato|encadernação; added=adicionado|adicionado em|data de adição; genres=gênero|género|gêneros|géneros|categoria|categorias
        tags=etiquetas|etiqueta|marcadores|palavras chave; wish=desejo|desejado|lista de desejos; lentto=emprestado a|emprestado para; lentsince=emprestado em|data de empréstimo; owned=possuído""",
    "nl" to """
        title=titel|boektitel; subtitle=ondertitel; authors=auteur|auteurs|schrijver|schrijfster|schrijvers; series=serie|reeks; volume=deel|volume|nummer|deelnummer
        description=beschrijving|samenvatting|flaptekst|omschrijving; note=notitie|notities|opmerking|opmerkingen|recensie|mijn recensie; publisher=uitgever|uitgeverij; published=jaar|jaar van uitgave|publicatiejaar|publicatiedatum|verschenen|uitgavejaar
        pages=pagina s|paginas|aantal pagina s|aantal bladzijden|bladzijden; translators=vertaler|vertalers|vertaling|vertaald door; rating=beoordeling|waardering|mijn beoordeling|sterren; read=gelezen
        readstatus=status|leesstatus|plank; language=taal; format=formaat|bindwijze|uitvoering; added=toegevoegd|toegevoegd op|datum toegevoegd; genres=genre|categorie|categorieën; tags=labels|trefwoorden|trefwoord
        wish=wens|verlanglijst; lentto=uitgeleend aan; lentsince=uitgeleend op|uitleendatum; owned=in bezit""",
    "pl" to """
        title=tytuł|tytuł książki; subtitle=podtytuł; authors=autor|autorzy|autorka|autor autorzy|pisarz; series=seria|cykl; volume=tom|numer|numer tomu|część
        description=opis|streszczenie; note=notatki|notatka|uwagi|komentarz|recenzja|moja recenzja; publisher=wydawnictwo|wydawca; published=rok|rok wydania|data wydania|data publikacji
        pages=strony|liczba stron|stron; translators=tłumacz|tłumacze|tłumaczenie|przekład; rating=ocena|moja ocena|gwiazdki; read=przeczytane|przeczytana|przeczytano; readstatus=status|półka|stan
        language=język; format=format|oprawa|okładka; added=dodano|data dodania; genres=gatunek|gatunki|kategoria|kategorie; tags=tagi|etykiety|słowa kluczowe; wish=życzenie|lista życzeń
        lentto=pożyczono|wypożyczono|pożyczone komu; lentsince=data pożyczenia|data wypożyczenia; owned=posiadam""",
    "cs" to """
        title=název|název knihy|titul; subtitle=podtitul|podnázev; authors=autor|autoři|autorka|spisovatel; series=série|edice|cyklus; volume=díl|svazek|číslo|číslo dílu
        description=popis|anotace|obsah; note=poznámka|poznámky|komentář|recenze|moje recenze; publisher=nakladatelství|nakladatel|vydavatel; published=rok|rok vydání|datum vydání|vydáno
        pages=strany|počet stran|stran|stránky; translators=překladatel|překlad|přeložil; rating=hodnocení|moje hodnocení|hvězdičky; read=přečteno|přečtená; readstatus=stav|police
        language=jazyk; format=formát|vazba; added=přidáno|datum přidání; genres=žánr|žánry|kategorie; tags=štítky|štítek|klíčová slova; wish=přání|seznam přání; lentto=půjčeno|půjčeno komu; lentsince=půjčeno dne|datum půjčení; owned=vlastním""",
    "sv" to """
        title=titel|boktitel; subtitle=undertitel; authors=författare|författarna; series=serie|bokserie; volume=del|volym|nummer|band; description=beskrivning|sammanfattning|baksidestext
        note=anteckning|anteckningar|kommentar|kommentarer|recension|min recension; publisher=förlag|utgivare; published=år|utgivningsår|utgivningsdatum|utgiven; pages=sidor|antal sidor|sidantal
        translators=översättare|översättning|översatt av; rating=betyg|mitt betyg|stjärnor; read=läst; readstatus=status|hylla|lässtatus; language=språk; format=format|bandtyp; added=tillagd|tillagt|datum tillagd
        genres=genre|genrer|kategori|kategorier; tags=taggar|etiketter|nyckelord; wish=önskan|önskelista; lentto=utlånad till; lentsince=utlånad|utlåningsdatum; owned=ägd|äger""",
    "da" to """
        title=titel|bogtitel; subtitle=undertitel; authors=forfatter|forfattere; series=serie|bogserie; volume=bind|del|nummer; description=beskrivelse|resumé|bagsidetekst
        note=note|noter|bemærkning|bemærkninger|kommentar|kommentarer|anmeldelse|min anmeldelse; publisher=forlag|udgiver; published=år|udgivelsesår|udgivelsesdato|udgivet; pages=sider|antal sider|sidetal
        translators=oversætter|oversættelse|oversat af; rating=bedømmelse|vurdering|min vurdering|stjerner; read=læst; readstatus=status|hylde|læsestatus; language=sprog; format=format|indbinding; added=tilføjet|dato tilføjet
        genres=genre|genrer|kategori|kategorier; tags=mærker|etiketter|nøgleord; wish=ønske|ønskeliste; lentto=udlånt til; lentsince=udlånt|udlånsdato; owned=ejer|ejet""",
    "no" to """
        title=tittel|boktittel; subtitle=undertittel; authors=forfatter|forfattere; series=serie|bokserie; volume=bind|del|nummer; description=beskrivelse|sammendrag|baksidetekst
        note=notat|notater|merknad|merknader|kommentar|kommentarer|anmeldelse|min anmeldelse; publisher=forlag|utgiver; published=år|utgivelsesår|utgivelsesdato|utgitt; pages=sider|antall sider|sidetall
        translators=oversetter|oversettelse|oversatt av; rating=vurdering|min vurdering|karakter|stjerner; read=lest; readstatus=status|hylle|lesestatus; language=språk; format=format|innbinding; added=lagt til|dato lagt til
        genres=sjanger|sjangere|kategori|kategorier; tags=etiketter|stikkord|nøkkelord; wish=ønske|ønskeliste; lentto=utlånt til; lentsince=utlånt|utlånsdato; owned=eier|eid""",
    "tr" to """
        title=başlık|kitap adı|kitap|eser adı; subtitle=alt başlık; authors=yazar|yazarlar|yazar adı; series=seri|dizi; volume=cilt|cilt no|sıra; description=açıklama|özet|tanıtım|arka kapak
        note=not|notlar|notlarım|yorum|yorumlar|inceleme; publisher=yayınevi|yayıncı; published=yıl|yayın yılı|basım yılı|yayın tarihi|basım tarihi; pages=sayfa|sayfa sayısı|sayfalar; translators=çevirmen|çeviren|çeviri
        rating=puan|puanım|değerlendirme|yıldız; read=okundu|okudum; readstatus=durum|okuma durumu|raf; language=dil; format=biçim|cilt tipi|format; added=eklendi|eklenme tarihi|ekleme tarihi
        genres=tür|türler|kategori|kategoriler; tags=etiket|etiketler|anahtar kelimeler; wish=istek|istek listesi; lentto=ödünç verilen|ödünç alan; lentsince=ödünç tarihi; owned=sahip""",
    "ru" to """
        title=название|название книги|заглавие; subtitle=подзаголовок; authors=автор|авторы|автор ы|писатель; series=серия|цикл; volume=том|номер|часть|номер в серии; description=описание|аннотация|содержание
        note=заметки|заметка|примечание|примечания|комментарий|комментарии|рецензия|отзыв|мой отзыв; publisher=издательство|издатель; published=год|год издания|год публикации|дата публикации|дата издания
        pages=страницы|страниц|количество страниц|число страниц|кол во страниц; translators=переводчик|переводчики|перевод; rating=оценка|моя оценка|рейтинг|звёзды; read=прочитано|прочитана|прочитал
        readstatus=статус|статус чтения|полка; language=язык; format=формат|переплёт|обложка; added=добавлено|дата добавления; genres=жанр|жанры|категория|категории; tags=теги|тег|метки|ключевые слова
        wish=желание|список желаний; lentto=одолжено|кому одолжено; lentsince=дата выдачи; owned=в наличии""",
)

/** Values that mean something; compared like the column names. */
internal object Vocabulary {
    private fun w(t: String) = t.split('|').map { de.gu471.yashelf.sortForm(it) }.toSet()
    val YES = w("ja|yes|y|j|true|wahr|1|x|✓|oui|vrai|sí|verdadero|sì|vero|sim|verdadeiro|waar|tak|prawda|ano|pravda|sann|sand|evet|doğru|да|истина") + setOf("✓", "✔", "☑", "+")
    val NO = w("nein|no|n|false|falsch|0|non|faux|falso|não|nee|onwaar|nie|fałsz|ne|nepravda|nej|falskt|falsk|nei|usann|hayır|yanlış|нет|ложь") + setOf("-", "–", "✗", "☐")
    val READ = w("read|finished|completed|read but unowned|gelesen|beendet|fertig|lu|terminé|leído|terminado|letto|finito|lido|concluído|gelezen|uitgelezen|przeczytane|przeczytana|přečteno|läst|læst|lest|okundu|okudum|прочитано")
    val BOOKMARKED = w("to read|planned|want to read|for later|tbr|will ich lesen|möchte ich lesen|zu lesen|geplant|à lire|por leer|quiero leer|da leggere|voglio leggere|quero ler|para ler|te lezen|wil ik lezen|chcę przeczytać|do przeczytania|chci číst|k přečtení|vill läsa|att läsa|vil læse|vil lese|okunacak|okumak istiyorum|хочу прочитать|в планах")
    val WISH = w("wishlist|wish list|wunschliste|wunsch|liste de souhaits|lista de deseos|lista dei desideri|lista de desejos|verlanglijst|lista życzeń|seznam přání|önskelista|ønskeliste|istek listesi|список желаний")
    val OWNERSHIP = w("your library|owned|i own it|deine bibliothek|im besitz")
    /** States that are exported as a shelf and are not tags. */
    val NOT_A_TAG = READ + BOOKMARKED + w("currently reading|did not finish|in progress|abandoned|your library")
}
