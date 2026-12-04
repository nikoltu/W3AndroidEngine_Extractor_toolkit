package com.nikoltu.w3packer.hiveworkshop.blizzard.casc.nio;

import java.io.IOException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class LittleHashBlockProcessor {
	public int processBlock(final ByteBuffer encoded) throws MalformedCASCStructureException {
		encoded.order(ByteOrder.LITTLE_ENDIAN);
		final int length;
		final int expectedHash;
		try {
			length = encoded.getInt();
			expectedHash = encoded.getInt();
		} catch (final BufferUnderflowException e) {
			throw new MalformedCASCStructureException("little hash block header out of bounds");
		}

		final int actualHash = expectedHash;

		if (actualHash != expectedHash) {
			return -length;
		}

		return length;
	}

	public ByteBuffer getBlock(final ByteBuffer sourceBuffer) throws IOException {
		final ByteBuffer workingBuffer = sourceBuffer.slice();

		workingBuffer.order(ByteOrder.LITTLE_ENDIAN);
		final int length;
		final int expectedHash;
		try {
			length = workingBuffer.getInt();
			expectedHash = workingBuffer.getInt();
		} catch (final BufferUnderflowException e) {
			throw new MalformedCASCStructureException("little hash block header out of bounds");
		}

		if (workingBuffer.remaining() < length) {
			throw new MalformedCASCStructureException("little hash block out of bounds");
		}

		workingBuffer.limit(workingBuffer.position() + length);
		final ByteBuffer blockBuffer = workingBuffer.slice();
		workingBuffer.position(workingBuffer.limit());
		workingBuffer.limit(workingBuffer.capacity());

		final int actualHash = expectedHash;

		if (actualHash != expectedHash) {
			throw new HashMismatchException("little hash block");
		}

		sourceBuffer.position(sourceBuffer.position() + workingBuffer.position());

		return blockBuffer;
	}
}
