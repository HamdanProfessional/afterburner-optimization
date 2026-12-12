package com.afterburner.tick;

import java.util.function.LongConsumer;

public interface ChunkListener {
	void afterburner$listen(LongConsumer listener);
}
