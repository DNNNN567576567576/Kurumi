package app.kurumi.core.metadata

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PersonPhotoTest {

    private fun item(id: String, label: String, url: String?) =
        ImdbSuggestItemDto(id = id, title = label, image = url?.let { ImdbImageDto(it) })

    @Test
    fun picksFirstMatchingPersonAndShrinksImage() {
        val items = listOf(
            item("tt1", "Tom Hanks", "https://x/a._V1_.jpg"),
            item("nm1", "Tom Hanks", "https://x/b._V1_.jpg"),
        )
        assertEquals("https://x/b._V1_UX300_.jpg", PublicFallbackClient.personPhoto("tom hanks", items))
    }

    @Test
    fun noLabelMatchOrUnknownPatternBehaves() {
        assertNull(PublicFallbackClient.personPhoto("A", listOf(item("nm1", "B", "https://x/b._V1_.jpg"))))
        assertEquals("https://x/raw.jpg", PublicFallbackClient.personPhoto("A", listOf(item("nm1", "A", "https://x/raw.jpg"))))
    }
}
