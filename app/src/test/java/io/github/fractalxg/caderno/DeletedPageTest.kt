package io.github.fractalxg.caderno
import org.junit.Assert.assertEquals
import org.junit.Test

class DeletedPageTest {
    @Test fun restoresPagesAndTheirSourcesOutOfOrder() {
        val sources = (0..3).map { PageSource("$it.jpg", "$it") }
        val original = Note().withSources(sources)
        val deleted = original.trashPages(setOf(0, 2), 10)
        val restored = deleted.restorePage(deleted.deletedPages[1].id).restorePage(deleted.deletedPages[0].id)
        assertEquals(original.sources, restored.sources)
        assertEquals(emptyList<DeletedPage>(), restored.deletedPages)
    }
}
