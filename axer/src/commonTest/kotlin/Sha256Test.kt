import io.github.orioneee.internal.utils.Sha256
import kotlin.test.Test
import kotlin.test.assertEquals

class Sha256Test {
    private fun sha(text: String) = Sha256.hex(text.encodeToByteArray())

    @Test
    fun knownVectors() {
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", sha(""))
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha("abc"))
        // 56 bytes: the length no longer fits in the first block.
        assertEquals(
            "248d6a61d20638b8e5c026930c3e6039a33ce45964ff2167f6ecedd419db06c1",
            sha("abcdbcdecdefdefgefghfghighijhijkijkljklmklmnlmnomnopnopq")
        )
        assertEquals(
            "cdc76e5c9914fb9281a1c7e284d73e67f1809a48a497200e046d39ccc7112cd0",
            sha("a".repeat(1_000_000))
        )
    }
}
