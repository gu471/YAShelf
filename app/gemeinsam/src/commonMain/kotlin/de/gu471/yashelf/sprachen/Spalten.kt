package de.gu471.yashelf.sprachen

/**
 * Spaltennamen fremder Tabellen für den CSV-Import, je Sprache `feld=name|name`. Groß, klein, Akzente und Satzzeichen sind egal.
 * Die eigenen Spaltennamen aller Oberflächensprachen kommen von selbst dazu und fehlen hier. Gibt es einen Namen in mehreren Sprachen
 * (französisch „Note“ = Bewertung, italienisch = Anmerkung), gilt die Sprache, in der die Tabelle die meisten Spalten hat.
 * Eine neue Sprache = ein Absatz hier; die App muss dafür nicht übersetzt sein.
 */
internal val SPALTEN: Map<String, String> = mapOf(
    // Englisch mit den Namen aus Goodreads, StoryGraph, Openreads und LibraryThing
    "en" to """
        titel=book title|name; untertitel=sub title; autoren=author|author name|author s|primary author|additional authors|secondary author|secondary authors|writer
        reihe=series name|series title|book series; band=vol|volume number|series number|number in series|series index|book number
        beschreibung=description|summary|synopsis; anmerkung=notes|note|review|my review|private notes|comment|comments|private comment
        verlag=publishing house|publisher name; erschienen=year published|publication year|published year|publication date|date published|published date|published at|release date|year
        seiten=page count|number of pages|num pages|no of pages; uebersetzer=translator|translators|translated by
        bewertung=my rating|star rating|stars|user rating; isbn=isbn13|isbn 13|isbn10|isbn 10|isbns|isbn uid|isbn number|ean|barcode
        gelesen=finished|is read|already read; lesestatus=status|read status|reading status|exclusive shelf|collections|shelf
        sprache=languages|book language; format=binding|book format|media|media type; hinzugefuegt=date added|added on|added at|entry date|date entered|created
        genres=genre|category|categories; tags=tag|bookshelves|labels|keywords; wunsch=wishlist|wish list|wanted
        verliehenan=loaned to|lent out to|borrower|borrowed by; verliehenam=loaned on|lent date|loan date; besitz=owned|owned copies|own; entfernt=deleted""",
    "de" to """
        titel=buchtitel|name; autoren=autor|autorin|autor in|autoren innen|autorinnen|verfasser|verfasserin|schriftsteller|urheber; reihe=serie|buchreihe|reihentitel|serientitel; band=bandnummer|nr|nummer|teil|folge|bd
        beschreibung=beschreibung|inhalt|inhaltsangabe|zusammenfassung; anmerkung=anmerkung|anmerkungen|notiz|notizen|bemerkung|bemerkungen|kommentar|rezension|meine rezension
        verlag=verleger|verlagsname; erschienen=erscheinungsjahr|erscheinungsdatum|jahr|veröffentlicht|erschienen am|veröffentlichungsdatum; seiten=seitenzahl|seitenanzahl|anzahl seiten|umfang
        uebersetzer=übersetzer|übersetzerin|übersetzt von; bewertung=meine bewertung|sterne|wertung; isbn=isbn nummer|isbn nr|strichcode; lesestatus=status|regal; sprache=buchsprache; format=einband|einbandart|bindung|ausgabe
        hinzugefuegt=hinzugefügt am|aufgenommen|erfasst|erfasst am|eingetragen am; genres=genre|kategorie|kategorien|gattung; tags=tag|schlagwort|schlagwörter|stichwort|stichwörter|etiketten
        wunsch=wunschliste|wunschbuch; verliehenan=ausgeliehen an|verborgt an|entliehen von; verliehenam=verliehen seit|ausgeliehen am|verliehen|ausgeliehen seit; besitz=besitz|im besitz|vorhanden; entfernt=gelöscht""",
    "fr" to """
        titel=titre|titre du livre; untertitel=sous titre; autoren=auteur|auteurs|auteur s|autrice|auteure|écrivain; reihe=série|cycle|saga; band=tome|volume|numéro|n|tome n
        beschreibung=description|résumé|synopsis|quatrième de couverture; anmerkung=notes|commentaire|commentaires|remarque|remarques|critique|mon avis|avis; verlag=éditeur|maison d édition|éditions
        erschienen=année|date de parution|date de publication|année de publication|année de parution|parution|publié; seiten=pages|nombre de pages|nb pages|nb de pages; uebersetzer=traducteur|traductrice|traducteurs|traduction|traduit par
        bewertung=note|ma note|évaluation|étoiles; gelesen=lu|déjà lu; lesestatus=statut|état de lecture|statut de lecture|étagère; sprache=langue; format=format|reliure; hinzugefuegt=ajouté|ajouté le|date d ajout
        genres=genre|genres|catégorie|catégories; tags=étiquettes|étiquette|mots clés|mot clé; wunsch=souhait|liste de souhaits|liste d envies; verliehenan=prêté à|emprunteur; verliehenam=prêté le|date de prêt; besitz=possédé""",
    "es" to """
        titel=título|titulo del libro; untertitel=subtítulo; autoren=autor|autora|autores|autor a|escritor; reihe=serie|saga|colección; band=volumen|tomo|número|vol|número en la serie
        beschreibung=descripción|sinopsis|resumen; anmerkung=notas|nota|comentario|comentarios|reseña|mi reseña|observaciones; verlag=editorial|editor; erschienen=año|año de publicación|fecha de publicación|publicado
        seiten=páginas|número de páginas|n páginas; uebersetzer=traductor|traductora|traductores|traducción; bewertung=valoración|calificación|puntuación|mi calificación|estrellas; gelesen=leído|leídos
        lesestatus=estado|estado de lectura|estante|estantería; sprache=idioma|lengua; format=formato|encuadernación; hinzugefuegt=añadido|agregado|fecha de alta|fecha añadido|fecha agregado; genres=género|géneros|categoría|categorías
        tags=etiquetas|etiqueta|palabras clave; wunsch=deseo|deseado|lista de deseos; verliehenan=prestado a; verliehenam=prestado el|fecha de préstamo; besitz=en propiedad""",
    "it" to """
        titel=titolo|titolo del libro; untertitel=sottotitolo; autoren=autore|autrice|autori|autore i|scrittore; reihe=serie|collana|saga|ciclo; band=volume|numero|vol|numero nella serie
        beschreibung=descrizione|trama|sinossi|riassunto; anmerkung=note|nota|commento|commenti|recensione|la mia recensione; verlag=editore|casa editrice; erschienen=anno|anno di pubblicazione|data di pubblicazione|pubblicato
        seiten=pagine|numero di pagine|n pagine; uebersetzer=traduttore|traduttrice|traduttori|traduzione; bewertung=valutazione|voto|il mio voto|stelle; gelesen=letto|letti; lesestatus=stato|stato di lettura|scaffale
        sprache=lingua; format=formato|rilegatura; hinzugefuegt=aggiunto|aggiunto il|data di aggiunta|data aggiunta; genres=genere|generi|categoria|categorie; tags=etichette|etichetta|parole chiave
        wunsch=desiderio|lista dei desideri; verliehenan=prestato a; verliehenam=prestato il|data prestito; besitz=posseduto""",
    "pt" to """
        titel=título|título do livro; untertitel=subtítulo; autoren=autor|autora|autores|autor a|escritor; reihe=série|coleção|colecção|saga; band=volume|tomo|número|vol|número na série
        beschreibung=descrição|sinopse|resumo; anmerkung=notas|anotações|comentário|comentários|resenha|minha resenha|observações; verlag=editora|editor; erschienen=ano|ano de publicação|data de publicação|publicado
        seiten=páginas|número de páginas|n de páginas; uebersetzer=tradutor|tradutora|tradutores|tradução; bewertung=avaliação|classificação|nota|minha avaliação|estrelas; gelesen=lido|lidos
        lesestatus=estado|status|estado de leitura|status de leitura|estante|prateleira; sprache=idioma|língua; format=formato|encadernação; hinzugefuegt=adicionado|adicionado em|data de adição; genres=gênero|género|gêneros|géneros|categoria|categorias
        tags=etiquetas|etiqueta|marcadores|palavras chave; wunsch=desejo|desejado|lista de desejos; verliehenan=emprestado a|emprestado para; verliehenam=emprestado em|data de empréstimo; besitz=possuído""",
    "nl" to """
        titel=titel|boektitel; untertitel=ondertitel; autoren=auteur|auteurs|schrijver|schrijfster|schrijvers; reihe=serie|reeks; band=deel|volume|nummer|deelnummer
        beschreibung=beschrijving|samenvatting|flaptekst|omschrijving; anmerkung=notitie|notities|opmerking|opmerkingen|recensie|mijn recensie; verlag=uitgever|uitgeverij; erschienen=jaar|jaar van uitgave|publicatiejaar|publicatiedatum|verschenen|uitgavejaar
        seiten=pagina s|paginas|aantal pagina s|aantal bladzijden|bladzijden; uebersetzer=vertaler|vertalers|vertaling|vertaald door; bewertung=beoordeling|waardering|mijn beoordeling|sterren; gelesen=gelezen
        lesestatus=status|leesstatus|plank; sprache=taal; format=formaat|bindwijze|uitvoering; hinzugefuegt=toegevoegd|toegevoegd op|datum toegevoegd; genres=genre|categorie|categorieën; tags=labels|trefwoorden|trefwoord
        wunsch=wens|verlanglijst; verliehenan=uitgeleend aan; verliehenam=uitgeleend op|uitleendatum; besitz=in bezit""",
    "pl" to """
        titel=tytuł|tytuł książki; untertitel=podtytuł; autoren=autor|autorzy|autorka|autor autorzy|pisarz; reihe=seria|cykl; band=tom|numer|numer tomu|część
        beschreibung=opis|streszczenie; anmerkung=notatki|notatka|uwagi|komentarz|recenzja|moja recenzja; verlag=wydawnictwo|wydawca; erschienen=rok|rok wydania|data wydania|data publikacji
        seiten=strony|liczba stron|stron; uebersetzer=tłumacz|tłumacze|tłumaczenie|przekład; bewertung=ocena|moja ocena|gwiazdki; gelesen=przeczytane|przeczytana|przeczytano; lesestatus=status|półka|stan
        sprache=język; format=format|oprawa|okładka; hinzugefuegt=dodano|data dodania; genres=gatunek|gatunki|kategoria|kategorie; tags=tagi|etykiety|słowa kluczowe; wunsch=życzenie|lista życzeń
        verliehenan=pożyczono|wypożyczono|pożyczone komu; verliehenam=data pożyczenia|data wypożyczenia; besitz=posiadam""",
    "cs" to """
        titel=název|název knihy|titul; untertitel=podtitul|podnázev; autoren=autor|autoři|autorka|spisovatel; reihe=série|edice|cyklus; band=díl|svazek|číslo|číslo dílu
        beschreibung=popis|anotace|obsah; anmerkung=poznámka|poznámky|komentář|recenze|moje recenze; verlag=nakladatelství|nakladatel|vydavatel; erschienen=rok|rok vydání|datum vydání|vydáno
        seiten=strany|počet stran|stran|stránky; uebersetzer=překladatel|překlad|přeložil; bewertung=hodnocení|moje hodnocení|hvězdičky; gelesen=přečteno|přečtená; lesestatus=stav|police
        sprache=jazyk; format=formát|vazba; hinzugefuegt=přidáno|datum přidání; genres=žánr|žánry|kategorie; tags=štítky|štítek|klíčová slova; wunsch=přání|seznam přání; verliehenan=půjčeno|půjčeno komu; verliehenam=půjčeno dne|datum půjčení; besitz=vlastním""",
    "sv" to """
        titel=titel|boktitel; untertitel=undertitel; autoren=författare|författarna; reihe=serie|bokserie; band=del|volym|nummer|band; beschreibung=beskrivning|sammanfattning|baksidestext
        anmerkung=anteckning|anteckningar|kommentar|kommentarer|recension|min recension; verlag=förlag|utgivare; erschienen=år|utgivningsår|utgivningsdatum|utgiven; seiten=sidor|antal sidor|sidantal
        uebersetzer=översättare|översättning|översatt av; bewertung=betyg|mitt betyg|stjärnor; gelesen=läst; lesestatus=status|hylla|lässtatus; sprache=språk; format=format|bandtyp; hinzugefuegt=tillagd|tillagt|datum tillagd
        genres=genre|genrer|kategori|kategorier; tags=taggar|etiketter|nyckelord; wunsch=önskan|önskelista; verliehenan=utlånad till; verliehenam=utlånad|utlåningsdatum; besitz=ägd|äger""",
    "da" to """
        titel=titel|bogtitel; untertitel=undertitel; autoren=forfatter|forfattere; reihe=serie|bogserie; band=bind|del|nummer; beschreibung=beskrivelse|resumé|bagsidetekst
        anmerkung=note|noter|bemærkning|bemærkninger|kommentar|kommentarer|anmeldelse|min anmeldelse; verlag=forlag|udgiver; erschienen=år|udgivelsesår|udgivelsesdato|udgivet; seiten=sider|antal sider|sidetal
        uebersetzer=oversætter|oversættelse|oversat af; bewertung=bedømmelse|vurdering|min vurdering|stjerner; gelesen=læst; lesestatus=status|hylde|læsestatus; sprache=sprog; format=format|indbinding; hinzugefuegt=tilføjet|dato tilføjet
        genres=genre|genrer|kategori|kategorier; tags=mærker|etiketter|nøgleord; wunsch=ønske|ønskeliste; verliehenan=udlånt til; verliehenam=udlånt|udlånsdato; besitz=ejer|ejet""",
    "no" to """
        titel=tittel|boktittel; untertitel=undertittel; autoren=forfatter|forfattere; reihe=serie|bokserie; band=bind|del|nummer; beschreibung=beskrivelse|sammendrag|baksidetekst
        anmerkung=notat|notater|merknad|merknader|kommentar|kommentarer|anmeldelse|min anmeldelse; verlag=forlag|utgiver; erschienen=år|utgivelsesår|utgivelsesdato|utgitt; seiten=sider|antall sider|sidetall
        uebersetzer=oversetter|oversettelse|oversatt av; bewertung=vurdering|min vurdering|karakter|stjerner; gelesen=lest; lesestatus=status|hylle|lesestatus; sprache=språk; format=format|innbinding; hinzugefuegt=lagt til|dato lagt til
        genres=sjanger|sjangere|kategori|kategorier; tags=etiketter|stikkord|nøkkelord; wunsch=ønske|ønskeliste; verliehenan=utlånt til; verliehenam=utlånt|utlånsdato; besitz=eier|eid""",
    "tr" to """
        titel=başlık|kitap adı|kitap|eser adı; untertitel=alt başlık; autoren=yazar|yazarlar|yazar adı; reihe=seri|dizi; band=cilt|cilt no|sıra; beschreibung=açıklama|özet|tanıtım|arka kapak
        anmerkung=not|notlar|notlarım|yorum|yorumlar|inceleme; verlag=yayınevi|yayıncı; erschienen=yıl|yayın yılı|basım yılı|yayın tarihi|basım tarihi; seiten=sayfa|sayfa sayısı|sayfalar; uebersetzer=çevirmen|çeviren|çeviri
        bewertung=puan|puanım|değerlendirme|yıldız; gelesen=okundu|okudum; lesestatus=durum|okuma durumu|raf; sprache=dil; format=biçim|cilt tipi|format; hinzugefuegt=eklendi|eklenme tarihi|ekleme tarihi
        genres=tür|türler|kategori|kategoriler; tags=etiket|etiketler|anahtar kelimeler; wunsch=istek|istek listesi; verliehenan=ödünç verilen|ödünç alan; verliehenam=ödünç tarihi; besitz=sahip""",
    "ru" to """
        titel=название|название книги|заглавие; untertitel=подзаголовок; autoren=автор|авторы|автор ы|писатель; reihe=серия|цикл; band=том|номер|часть|номер в серии; beschreibung=описание|аннотация|содержание
        anmerkung=заметки|заметка|примечание|примечания|комментарий|комментарии|рецензия|отзыв|мой отзыв; verlag=издательство|издатель; erschienen=год|год издания|год публикации|дата публикации|дата издания
        seiten=страницы|страниц|количество страниц|число страниц|кол во страниц; uebersetzer=переводчик|переводчики|перевод; bewertung=оценка|моя оценка|рейтинг|звёзды; gelesen=прочитано|прочитана|прочитал
        lesestatus=статус|статус чтения|полка; sprache=язык; format=формат|переплёт|обложка; hinzugefuegt=добавлено|дата добавления; genres=жанр|жанры|категория|категории; tags=теги|тег|метки|ключевые слова
        wunsch=желание|список желаний; verliehenan=одолжено|кому одолжено; verliehenam=дата выдачи; besitz=в наличии""",
)

/** Werte, die etwas bedeuten; verglichen wie die Spaltennamen. */
internal object Woerter {
    private fun w(t: String) = t.split('|').map { de.gu471.yashelf.sortierForm(it) }.toSet()
    val JA = w("ja|yes|y|j|true|wahr|1|x|✓|oui|vrai|sí|verdadero|sì|vero|sim|verdadeiro|waar|tak|prawda|ano|pravda|sann|sand|evet|doğru|да|истина") + setOf("✓", "✔", "☑", "+")
    val NEIN = w("nein|no|n|false|falsch|0|non|faux|falso|não|nee|onwaar|nie|fałsz|ne|nepravda|nej|falskt|falsk|nei|usann|hayır|yanlış|нет|ложь") + setOf("-", "–", "✗", "☐")
    val GELESEN = w("read|finished|completed|read but unowned|gelesen|beendet|fertig|lu|terminé|leído|terminado|letto|finito|lido|concluído|gelezen|uitgelezen|przeczytane|przeczytana|přečteno|läst|læst|lest|okundu|okudum|прочитано")
    val VORGEMERKT = w("to read|planned|want to read|for later|tbr|will ich lesen|möchte ich lesen|zu lesen|geplant|à lire|por leer|quiero leer|da leggere|voglio leggere|quero ler|para ler|te lezen|wil ik lezen|chcę przeczytać|do przeczytania|chci číst|k přečtení|vill läsa|att läsa|vil læse|vil lese|okunacak|okumak istiyorum|хочу прочитать|в планах")
    val WUNSCH = w("wishlist|wish list|wunschliste|wunsch|liste de souhaits|lista de deseos|lista dei desideri|lista de desejos|verlanglijst|lista życzeń|seznam přání|önskelista|ønskeliste|istek listesi|список желаний")
    val BESITZ = w("your library|owned|i own it|deine bibliothek|im besitz")
    /** Zustände, die als Regal exportiert werden und keine Tags sind. */
    val KEIN_TAG = GELESEN + VORGEMERKT + w("currently reading|did not finish|in progress|abandoned|your library")
}
