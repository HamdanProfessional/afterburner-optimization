package com.afterburner.ai;

public interface MaskedSlot {
	void afterburner$attach(MaskedBrain brain, long bit);

	long afterburner$bit();

	boolean afterburner$has();
}
