package com.afterburner.client.system;

import com.afterburner.Afterburner;
import org.lwjgl.system.APIUtil;
import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.Platform;
import org.lwjgl.system.SharedLibrary;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.locks.LockSupport;

public final class JvmThreads {
	private static final String[] NAMES = {"C1 CompilerThread", "C2 CompilerThread", "JVMCI CompilerThread", "G1 "};
	private static final int TH32CS_SNAPTHREAD = 0x4;
	private static final int THREAD_QUERY_LIMITED_INFORMATION = 0x0800, THREAD_SET_LIMITED_INFORMATION = 0x0400;
	private static final int THREAD_PRIORITY_NORMAL = 0;
	private static final int ENTRY_SIZE = 28, ENTRY_THREAD = 8, ENTRY_OWNER = 12;
	private static final long RESCAN_NANOS = 5_000_000_000L;

	private static long snapshot, first, next, open, describe, getPriority, setPriority, close, localFree;
	private static int pid;
	private static volatile boolean playing;
	private static Thread worker;
	private static final Map<Integer, Integer> lowered = new HashMap<>();

	private JvmThreads() {
	}

	public static void setPlaying(boolean play) {
		if (Platform.get() != Platform.WINDOWS) return;
		playing = play;
		if (worker == null) {
			if (!play) return;
			worker = new Thread(JvmThreads::run, "Afterburner JVM thread priority");
			worker.setDaemon(true);
			worker.setPriority(Thread.MAX_PRIORITY);
			worker.start();
		} else {
			LockSupport.unpark(worker);
		}
	}

	private static void run() {
		try {
			SharedLibrary k32 = APIUtil.apiCreateLibrary("kernel32");
			snapshot = k32.getFunctionAddress("CreateToolhelp32Snapshot");
			first = k32.getFunctionAddress("Thread32First");
			next = k32.getFunctionAddress("Thread32Next");
			open = k32.getFunctionAddress("OpenThread");
			describe = k32.getFunctionAddress("GetThreadDescription");
			getPriority = k32.getFunctionAddress("GetThreadPriority");
			setPriority = k32.getFunctionAddress("SetThreadPriority");
			close = k32.getFunctionAddress("CloseHandle");
			localFree = k32.getFunctionAddress("LocalFree");
			long currentPid = k32.getFunctionAddress("GetCurrentProcessId");
			if (snapshot == 0 || first == 0 || next == 0 || open == 0 || describe == 0 || getPriority == 0 || setPriority == 0
					|| close == 0 || localFree == 0 || currentPid == 0) {
				Afterburner.LOGGER.info("[Afterburner] JVM thread priority: kernel32 lacks a function (Windows older than 10 1607?), left alone");
				return;
			}
			pid = JNI.invokeI(currentPid);
			boolean logged = false;
			while (true) {
				boolean play = playing;
				if (play || !lowered.isEmpty()) {
					int changed = scan(play);
					if (changed > 0 && !logged) {
						Afterburner.LOGGER.info("[Afterburner] JVM thread priority: {} compiler and GC threads at normal priority while playing", changed);
						logged = true;
					} else if (changed > 0) {
						Afterburner.LOGGER.debug("[Afterburner] JVM thread priority: {} threads {}", changed, play ? "lowered" : "put back");
					}
				}
				if (play) LockSupport.parkNanos(RESCAN_NANOS);
				else LockSupport.park();
			}
		} catch (Throwable e) {
			Afterburner.LOGGER.warn("[Afterburner] JVM thread priority: stopped", e);
		}
	}

	private static int scan(boolean play) {
		long snap = JNI.invokeP(TH32CS_SNAPTHREAD, 0, snapshot);
		if (snap == -1L || snap == 0) return 0;
		int changed = 0;
		try (MemoryStack stack = MemoryStack.stackPush()) {
			long entry = stack.ncalloc(8, ENTRY_SIZE, 1);
			long name = stack.ncalloc(8, 8, 1);
			MemoryUtil.memPutInt(entry, ENTRY_SIZE);
			for (int ok = JNI.invokePPI(snap, entry, first); ok != 0; ok = JNI.invokePPI(snap, entry, next)) {
				if (MemoryUtil.memGetInt(entry + ENTRY_OWNER) != pid) continue;
				int id = MemoryUtil.memGetInt(entry + ENTRY_THREAD);
				Integer before = lowered.get(id);
				if (!play && before == null) continue;
				long thread = JNI.invokePP(THREAD_QUERY_LIMITED_INFORMATION | THREAD_SET_LIMITED_INFORMATION, 0, id & 0xFFFFFFFFL, open);
				if (thread == 0) continue;
				try {
					int priority = JNI.invokePI(thread, getPriority);
					if (play ? priority <= THREAD_PRIORITY_NORMAL || priority > 15 : priority != THREAD_PRIORITY_NORMAL) continue;
					if (!jvmThread(thread, name)) continue;
					if (JNI.invokePI(thread, play ? THREAD_PRIORITY_NORMAL : before, setPriority) == 0) continue;
					if (play) lowered.put(id, priority);
					changed++;
				} finally {
					JNI.invokePI(thread, close);
				}
			}
		} finally {
			JNI.invokePI(snap, close);
		}
		if (!play) lowered.clear();
		return changed;
	}

	private static boolean jvmThread(long thread, long name) {
		MemoryUtil.memPutAddress(name, 0);
		if (JNI.invokePPI(thread, name, describe) < 0) return false;
		long text = MemoryUtil.memGetAddress(name);
		if (text == 0) return false;
		String threadName = MemoryUtil.memUTF16(text);
		JNI.invokePP(text, localFree);
		for (String prefix : NAMES) {
			if (threadName.startsWith(prefix)) return true;
		}
		return false;
	}
}
