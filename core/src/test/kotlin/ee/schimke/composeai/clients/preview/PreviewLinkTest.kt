package ee.schimke.composeai.clients.preview

import com.google.common.truth.Truth.assertThat
import de.infix.testBalloon.framework.core.testSuite
import ee.schimke.composeai.clients.SessionLink
import ee.schimke.composeai.clients.SessionTarget

val PreviewLinkTest by testSuite {
  test("editor permalink is a design") {
    val link = PreviewLink.parse("https://ui.coo.ee/ui-builder/cheeky-raccoon")
    assertThat(link)
      .isEqualTo(PreviewLink.Design(ServerAddress("ui.coo.ee", 443, true), "cheeky-raccoon"))
    assertThat((link as PreviewLink.Design).editorUrl)
      .isEqualTo("https://ui.coo.ee/ui-builder/cheeky-raccoon")
  }

  test("catalog scoped editor link keeps token and revision") {
    val link =
      PreviewLink.parse(
        "http://10.0.0.2:8723/ui-builder/m3-catalog/home%20screen?token=t&revision=4",
      )
    assertThat(link)
      .isEqualTo(PreviewLink.Design(ServerAddress("10.0.0.2", 8723, false), "home screen", "t", 4))
  }

  test("any design api route is the design so it keeps following edits") {
    val link = PreviewLink.parse("https://h/api/ui-builder/v1/designs/d1/export.rc?token=t")
    assertThat(link).isEqualTo(PreviewLink.Design(ServerAddress("h", 443, true), "d1", "t"))
  }

  test("custom design scheme") {
    val link = PreviewLink.parse("composeai://design?host=h&id=d&token=t&secure=true")
    assertThat(link).isEqualTo(PreviewLink.Design(ServerAddress("h", 443, true), "d", "t"))
    assertThat(PreviewLink.parse("composeai://design?host=h&id=d"))
      .isEqualTo(PreviewLink.Design(ServerAddress("h", SessionLink.DEFAULT_PORT, false), "d"))
  }

  test("served rc is a remote document") {
    val link = PreviewLink.parse("https://preview.coo.ee/m3/render/Button.rc?token=t")
    assertThat(link)
      .isEqualTo(
        PreviewLink.RemoteDocument("https://preview.coo.ee/m3/render/Button.rc?token=t", "t"),
      )
    assertThat(link!!.label).isEqualTo("Button.rc")
  }

  test("custom rc scheme") {
    assertThat(PreviewLink.parse("composeai://rc?src=https%3A%2F%2Fcdn%2Fcard.rc"))
      .isEqualTo(PreviewLink.RemoteDocument("https://cdn/card.rc"))
  }

  test("local files are local documents") {
    assertThat(PreviewLink.parse("content://downloads/42"))
      .isEqualTo(PreviewLink.LocalDocument("content://downloads/42"))
  }

  test("session links still stream") {
    val link = PreviewLink.parse("composeai://session?host=h&preview=p&token=t")
    assertThat(link).isInstanceOf(PreviewLink.Stream::class.java)
    assertThat(PreviewLink.parse("ws://h:7341/ws/Foo?token=t"))
      .isEqualTo(PreviewLink.Stream(SessionLink("h", 7341, "t", SessionTarget.Preview("Foo"))))
  }

  test("catalog viewer and render links are catalog previews") {
    val server = ServerAddress("preview.coo.ee", 443, true)
    val viewer =
      PreviewLink.parse(
        "https://preview.coo.ee/homeassistant-remotecompose/p/card-alarm-light__ideal__default__light__compact",
      ) as PreviewLink.CatalogPreview
    assertThat(viewer)
      .isEqualTo(
        PreviewLink.CatalogPreview(
          server,
          "homeassistant-remotecompose",
          "card-alarm-light__ideal__default__light__compact",
        ),
      )
    // The .rc beside the .png the catalog serves.
    assertThat(viewer.rcUrl)
      .isEqualTo(
        "https://preview.coo.ee/homeassistant-remotecompose/render/card-alarm-light__ideal__default__light__compact.rc",
      )
    assertThat(viewer.pngUrl)
      .endsWith("/render/card-alarm-light__ideal__default__light__compact.png")
    assertThat(viewer.stream("t").webSocketUrl())
      .isEqualTo(
        "wss://preview.coo.ee:443/homeassistant-remotecompose/ws/card-alarm-light__ideal__default__light__compact?token=t",
      )

    assertThat(PreviewLink.parse("https://preview.coo.ee/m3/render/Button.png?token=t"))
      .isEqualTo(PreviewLink.CatalogPreview(server, "m3", "Button", "t"))
    // The default catalog's viewer, which used to need a token to open at all.
    assertThat(PreviewLink.parse("http://h:7341/p/Foo"))
      .isEqualTo(PreviewLink.CatalogPreview(ServerAddress("h", 7341, false), null, "Foo"))
  }

  test("uploaded documents play from raw") {
    val link = PreviewLink.parse("https://preview.coo.ee/d/AbC123") as PreviewLink.RemoteDocument
    assertThat(link.url).isEqualTo("https://preview.coo.ee/d/AbC123/raw")
    assertThat(link.label).isEqualTo("AbC123")
    assertThat(PreviewLink.parse("https://preview.coo.ee/d/AbC123/raw")).isEqualTo(link)
    assertThat(PreviewLink.parse("https://preview.coo.ee/d/AbC123/render.png")).isNull()
  }

  test("garbage is null") {
    assertThat(PreviewLink.parse("")).isNull()
    assertThat(PreviewLink.parse("ftp://h/a.rc")).isNull()
    assertThat(PreviewLink.parse("https://h/somewhere")).isNull()
    assertThat(PreviewLink.parse("https://h/ui-builder/")).isNull()
  }

  test("session scoped stream url round trips") {
    val link = SessionLink("h", 443, "t", SessionTarget.Preview("p", "native-1"), secure = true)
    assertThat(link.webSocketUrl()).isEqualTo("wss://h:443/native-1/ws/p?token=t")
    assertThat(SessionLink.parse(link.webSocketUrl())).isEqualTo(link)
    assertThat(SessionLink.parse(link.toUri())).isEqualTo(link)
  }

  test("tokenless stream omits the query") {
    val link = SessionLink("h", 80, "", SessionTarget.Preview("p", "s"))
    assertThat(link.webSocketUrl()).isEqualTo("ws://h:80/s/ws/p")
  }

  test("device profile overrides and environment") {
    val device =
      DeviceProfile(1080, 2400, 2.625f, fontScale = 1.3f, dark = true, localeTag = "de-DE")
    assertThat(device.widthDp).isEqualTo(411)
    assertThat(device.heightDp).isEqualTo(914)
    assertThat(device.streamOverrides())
      .containsExactly(
        "widthPx",
        "1080",
        "heightPx",
        "2400",
        "density",
        "2.625",
        "fontScale",
        "1.3",
        "uiMode",
        "dark",
        "localeTag",
        "de-DE",
      )
  }
}
