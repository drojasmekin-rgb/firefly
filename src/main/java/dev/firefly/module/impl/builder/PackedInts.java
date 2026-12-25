package dev.firefly.module.impl.builder;

/** Reads the tightly packed block indices litematics use, where an entry can straddle two longs. */
final class PackedInts {
	private final long[] data;
	private final int bits;
	private final long mask;

	PackedInts(long[] data, int paletteSize, long entries) {
		this.data = data;
		this.bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(paletteSize - 1));
		this.mask = (1L << bits) - 1L;
		if (data.length < (entries * bits + 63L) / 64L) {
			throw new IllegalArgumentException("The block data is cut short");
		}
	}

	int get(long index) {
		long bit = index * bits;
		int word = (int) (bit >>> 6);
		int offset = (int) (bit & 63L);
		long value = data[word] >>> offset;
		if (offset + bits > 64) {
			value |= data[word + 1] << 64 - offset;
		}
		return (int) (value & mask);
	}
}
