package io.github.saifullah.nurani.ads.multi.internal

import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.layout.LazyLayoutIntervalContent
import androidx.compose.foundation.lazy.layout.MutableIntervalList
import androidx.compose.runtime.Composable
import io.github.saifullah.nurani.ads.multi.compose.itemsWithAds
import kotlin.test.Test
import kotlin.test.assertEquals

/** Compose crashes when two items of a list on screen have the same key. */
class AdItemKeysTest {
    @Test
    fun twoBlocksInOneListShareNoKeys() {
        val keys = keysOf {
            ads(count = 12)
            ads(count = 12)
        }
        assertEquals(28, keys.size)
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun blocksWithTheirOwnItemKeysShareNoKeysEither() {
        val keys = keysOf {
            ads(count = 12) { "featured $it" }
            item { }
            ads(count = 12) { "latest $it" }
        }
        assertEquals(29, keys.size)
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun adsKeepTheirKeysWhenItemsAndHeadersAreAdded() {
        val before = keysOf { ads(count = 12) { it } }.filterIsInstance<String>()
        val after = keysOf {
            item { }
            ads(count = 13) { it - 1 }
        }.filterIsInstance<String>()
        assertEquals(2, before.size)
        assertEquals(before, after)
    }

    private fun LazyListScope.ads(count: Int, itemKey: ((Int) -> Any)? = null) = itemsWithAds(
        items = List(count) { it },
        repeatEvery = 5,
        itemKey = itemKey,
        ad = { },
        item = { },
    )

    /** The key of every item, null for an item without one. */
    private fun keysOf(content: LazyListScope.() -> Unit): List<Any?> {
        val list = FakeList().apply(content)
        return List(list.itemCount) { position ->
            list.withInterval(position) { index, interval -> interval.key?.invoke(index) }
        }
    }
}

/** Collects items the way `LazyColumn` does. */
private class FakeList : LazyLayoutIntervalContent<FakeList.Block>(), LazyListScope {
    class Block(
        override val key: ((index: Int) -> Any)?,
        override val type: (index: Int) -> Any?,
    ) : Interval

    override val intervals = MutableIntervalList<Block>()

    override fun items(
        count: Int,
        key: ((index: Int) -> Any)?,
        contentType: (index: Int) -> Any?,
        itemContent: @Composable LazyItemScope.(index: Int) -> Unit,
    ) = intervals.addInterval(count, Block(key, contentType))

    override fun item(key: Any?, contentType: Any?, content: @Composable LazyItemScope.() -> Unit) =
        intervals.addInterval(1, Block(key?.let { { _ -> it } }) { contentType })
}
