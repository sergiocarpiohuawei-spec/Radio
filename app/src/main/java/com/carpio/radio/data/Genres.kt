package com.carpio.radio.data

/** Géneros que se muestran como filtros, con las etiquetas de Radio-Browser que agrupan. */
enum class Genre(val label: String, val keys: List<String>) {
    NEWS("Noticias", listOf("news", "noticias", "talk", "hablada", "informativ", "actualidad")),
    SPORTS("Deportes", listOf("sport", "deporte", "futbol", "fútbol")),
    POP("Pop y éxitos", listOf("pop", "hits", "top 40", "top40", "exitos", "éxitos", "contemporary")),
    ROCK("Rock", listOf("rock", "indie", "metal", "alternative")),
    DANCE("Dance", listOf("dance", "electronic", "electrónica", "electronica", "house", "edm", "techno", "trance")),
    CLASSICS("Clásicos 70-90", listOf("70s", "80s", "90s", "oldies", "classic hits", "retro", "remember")),
    LATIN("Latina", listOf("latin", "reggaeton", "salsa", "cumbia", "urban", "bachata")),
    CLASSICAL("Clásica y jazz", listOf("classical", "clasica", "clásica", "jazz", "blues", "opera")),
    CHILL("Chill", listOf("chill", "lounge", "ambient", "relax")),
    FLAMENCO("Flamenco y copla", listOf("flamenco", "copla", "rumba", "sevillanas")),
    RELIGION("Religiosa", listOf("relig", "christian", "catol", "católic", "cristian", "gospel"));

    fun matches(station: Station): Boolean =
        station.tags.any { tag -> keys.any { k -> tag.contains(k, ignoreCase = true) } }
}
