package com.afterburner.client.render;

public interface BulkTarget {
	long afterburner$reserveBulk(int n);

	long afterburner$reserveBulkBlock(int n);
}
