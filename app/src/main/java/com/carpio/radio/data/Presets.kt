package com.carpio.radio.data

/** Emisoras que vienen de serie. Los enlaces se refrescan con Radio-Browser si dejan de funcionar. */
object Presets {
    val all: List<Station> = listOf(
        Station(
            id = "preset:ser", name = "Cadena SER",
            urls = listOf(
                "https://playerservices.streamtheworld.com/api/livestream-redirect/CADENASER.mp3",
                "https://27953.live.streamtheworld.com/CADENASER_ALT1AAC.aac",
            ),
            favicon = "https://cadenaser00.epimg.net/estaticos/recursosgraficos/img/app/ser_192.png",
            tags = listOf("noticias", "deportes"), rbUuid = "78b543d6-bdee-444a-a846-c626642c41bb",
        ),
        Station(
            id = "preset:cope", name = "COPE",
            urls = listOf(
                "https://net1-cope-rrcast.flumotion.com/cope/net1.mp3",
                "https://net1-cope-rrcast.flumotion.com/cope/net1-low.mp3",
                "http://flucast14-h-cloud.flumotion.com/cope/net1.mp3",
            ),
            favicon = "https://www.cope.es/favicon/cope/apple-touch-icon-192x192.png",
            tags = listOf("noticias", "deportes"), rbUuid = "00526b4f-47a3-432d-baca-f914c1273f0b",
        ),
        Station(
            id = "preset:ondacero", name = "Onda Cero",
            urls = listOf(
                "https://atres-live.ondacero.es/live/ondacero/master.m3u8",
                "https://atres-live.ondacero.es/live/ondacero/bitrate_1.m3u8",
            ),
            favicon = "https://statics.atresmedia.com/ondacero/webapp/static/logotipo.svg",
            tags = listOf("noticias"), rbUuid = "f689bded-29d7-41f4-866d-55e0e18591db",
        ),
        Station(
            id = "preset:rne", name = "RNE Radio Nacional",
            urls = listOf(
                "https://rtvelivestream.rtve.es/rtvesec/rne/rne_r1_main.m3u8",
                "https://dispatcher.rndfnk.com/crtve/rne1/mad/mp3/high",
            ),
            favicon = "https://img2.rtve.es/a/3893534/square/?h=320",
            tags = listOf("noticias"), rbUuid = "4a629927-b026-4cea-a093-4cf44ec69af5",
        ),
        Station(
            id = "preset:los40", name = "LOS40",
            urls = listOf(
                "https://playerservices.streamtheworld.com/api/livestream-redirect/LOS40.mp3",
                "https://20103.live.streamtheworld.com/LOS40_SC",
            ),
            favicon = "https://los40es00.epimg.net/iconos/v1.x/v1.0/touch-apple.png",
            tags = listOf("pop", "éxitos"), rbUuid = "82944839-7de9-446e-9521-cf10bffc98f7",
        ),
        Station(
            id = "preset:cadena100", name = "Cadena 100",
            urls = listOf(
                "https://cadena100-cope.flumotion.com/playlist.m3u8",
                "http://cadena100-streamers-mp3.flumotion.com/cope/cadena100.mp3",
            ),
            favicon = "https://www.cadena100.es/estaticos/apple-touch-icon-192x192.png",
            tags = listOf("pop", "éxitos"), rbUuid = "6757ab04-3797-4f82-b79c-46e957d65a5f",
        ),
        Station(
            id = "preset:europafm", name = "Europa FM",
            urls = listOf(
                "https://atres-live.europafm.com/live/europafm/master.m3u8",
                "https://atres-live.europafm.com/live/europafm/bitrate_1.m3u8",
            ),
            favicon = "https://graph.facebook.com/tueuropafm/picture?width=200&height=200",
            tags = listOf("pop", "éxitos"),
        ),
        Station(
            id = "preset:rockfm", name = "Rock FM",
            urls = listOf(
                "https://rockfm-cope-rrcast.flumotion.com/cope/rockfm.mp3",
                "https://rockfm-cope-rrcast.flumotion.com/cope/rockfm-low.mp3",
                "https://rockfm-cope.flumotion.com/playlist.m3u8",
            ),
            favicon = "https://www.rockfm.fm/estaticos/apple-touch-icon-192x192.png",
            tags = listOf("rock"), rbUuid = "e46649e5-adff-42fb-b991-74d3de402576",
        ),
        Station(
            id = "preset:kissfm", name = "Kiss FM",
            urls = listOf(
                "https://kissfm.kissfmradio.cires21.com/kissfm.mp3",
                "https://bbkissfm.kissfmradio.cires21.com/bbkissfm.mp3",
                "https://adhandler.kissfmradio.cires21.com/get_link?url=https://bbkissfm.kissfmradio.cires21.com/bbkissfm.mp3",
            ),
            favicon = "https://www.kissfm.es/wp-content/uploads/2020/09/favicon_KISS.jpg",
            tags = listOf("pop", "clásicos"), rbUuid = "6f865173-8dc8-48e7-bbb8-c30a0261c074",
        ),
        Station(
            id = "preset:dial", name = "Cadena Dial",
            urls = listOf(
                "https://playerservices.streamtheworld.com/api/livestream-redirect/CADENADIAL.mp3",
                "http://playerservices.streamtheworld.com/api/livestream-redirect/CADENADIAL.mp3",
            ),
            favicon = "https://www.cadenadial.com/wp-content/uploads/2024/03/cropped-512x512_favicon_dial-180x180.png",
            tags = listOf("pop", "español"), rbUuid = "84c6f3cc-3c66-415d-aff5-050b5f330adc",
        ),
        Station(
            id = "preset:marca", name = "Radio MARCA",
            urls = listOf(
                "https://playerservices.streamtheworld.com/api/livestream-redirect/RADIOMARCA_NACIONAL_SC",
                "https://www.marca.com/radio/geoblock/getSrcApp.php?dial=Nacional&dist=radiomarcaweb",
            ),
            favicon = "https://www.marca.com/apple-touch-icon-precomposed.png",
            tags = listOf("deportes"), rbUuid = "07dbb40c-f3a8-4f45-925d-c16ef08c7293",
        ),
    )
}
