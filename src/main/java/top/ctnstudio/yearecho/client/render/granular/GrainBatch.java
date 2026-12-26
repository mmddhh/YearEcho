package top.ctnstudio.yearecho.client.render.granular;

import static top.ctnstudio.yearecho.client.render.granular.GrainLayout.STRIDE;
import static top.ctnstudio.yearecho.client.render.granular.GrainLayout.PAGE;
import static top.ctnstudio.yearecho.client.render.granular.GrainLayout.STATE_BYTES;
import static top.ctnstudio.yearecho.client.render.granular.GrainLayout.MAX_GROUPS;
import static top.ctnstudio.yearecho.client.render.granular.GrainLayout.STEP;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;

import static org.lwjgl.opengl.GL43C.*;

public class GrainBatch implements AutoCloseable {
	public static final int LOOSE = 0, AIR = 1, BASIN = 2, WALL = 4;
	static final int WORLD = 6;
	static final int WIDTH = 72;
	static final int COVERAGE_WORDS = WIDTH * WIDTH * WIDTH / 32;
	private static final int[] FACES = {0, 2, 3, 0, 3, 1, 4, 5, 7, 4, 7, 6, 0, 4, 6, 0, 6, 2, 1, 3, 7, 1, 7, 5, 0, 1, 5, 0, 5, 4, 2, 6, 7, 2, 7, 3};
	private final int[] buffers = new int[8];
	private final int[] oldBuffers = new int[7];
	private final long[] offsets = new long[7], sizes = new long[7];
	private final int maxPages, hardwareLimit;
	private final ArrayDeque<Integer> free = new ArrayDeque<>();
	private final LinkedHashMap<Integer, Track> history = new LinkedHashMap<>(256, .75f, true);
	private final Track[] visible = new Track[MAX_GROUPS];
	private final ArrayList<Track> transfers = new ArrayList<>();
	private int staging, stagingCapacity;
	private int stagedCount, lastCount;
	private long fence;
	private boolean sampleRequested, hasWorld, capturePositions, measureBounds;
	private boolean reusable, previousWorld;
	private int previousGroups;
	private IntBuffer sampled;
	private final int coverage;
	private int rigidLimit, limit;
	private final int contacts;
	private int rigidCount;
	private int lastRigidCount;
	private IntBuffer work;
	private FloatBuffer groups, scene;
	private final int compute;
	private final int join;
	private final int draw;
	private final int vao;
	private final int sampler;
	private final int target;
	private boolean hasSnow;
	private final int matrixUniform;
	private final int deltaUniform;
	private final int phaseUniform;
	private final int substepUniform;
	private final int gridUniform;
	private final int contactGridUniform;
	private final int activeCountUniform;
	private final int countOnlyUniform;
	private final int lightmapUniform;
	private final int alphaUniform;
	private final int contactPassUniform;
	private final int joinedUniform;
	private final int coverageMatrixUniform;
	private final int boundsUniform;
	private final int positionUniform;
	private int capacity, pages, allocatedPages, count, tasks, groupCount, lightmap;
	private int hashSize, frame;
	private double remainder;
	private boolean advanced;

	public GrainBatch(int budget) throws IOException {
		this(budget, 4096);
	}

	public GrainBatch(int budget, int rigidBudget) throws IOException {
		rigidLimit = Math.min(8192, Math.max(0, rigidBudget));
		if (!supported()) {
			throw new IllegalStateException("Missing GL 4.3 storage buffers");
		}
		long blockLimit = glGetInteger64(GL_MAX_SHADER_STORAGE_BLOCK_SIZE);
		hardwareLimit = GrainLayout.hardwareLimit(blockLimit);
		limit = Math.min(hardwareLimit, Math.max(1, budget));
		maxPages = GrainLayout.pageLimit(blockLimit, hardwareLimit);
		int oldVao = glGetInteger(GL_VERTEX_ARRAY_BINDING);
		try {
			compute = program("motion.comp");
			contacts = program("contacts.comp");
			coverage = program("coverage.comp");
			join = program("join.comp");
			draw = program("cube.vert", "cube.frag");
			matrixUniform = glGetUniformLocation(draw, "viewProjection");
			deltaUniform = glGetUniformLocation(compute, "delta");
			phaseUniform = glGetUniformLocation(compute, "phase");
			substepUniform = glGetUniformLocation(compute, "substep");
			gridUniform = glGetUniformLocation(compute, "gridMask");
			contactGridUniform = glGetUniformLocation(contacts, "gridMask");
			activeCountUniform = glGetUniformLocation(contacts, "activeCount");
			countOnlyUniform = glGetUniformLocation(contacts, "countOnly");
			glProgramUniform1f(contacts, glGetUniformLocation(contacts, "delta"), (float) STEP);
			lightmapUniform = glGetUniformLocation(draw, "useLightmap");
			alphaUniform = glGetUniformLocation(draw, "alpha");
			contactPassUniform = glGetUniformLocation(draw, "contactPass");
			joinedUniform = glGetUniformLocation(draw, "joined");
			coverageMatrixUniform = glGetUniformLocation(coverage, "viewProjection");
			boundsUniform = glGetUniformLocation(coverage, "boundsOffset");
			positionUniform = glGetUniformLocation(coverage, "positionOffset");
			groups = MemoryUtil.memAllocFloat(STRIDE * MAX_GROUPS);
			work = MemoryUtil.memAllocInt(3 * 65535);
			scene = MemoryUtil.memAllocFloat(Math.min(4_194_304, Math.max(65536, limit * 4)));
			glGenBuffers(buffers);
			vao = glGenVertexArrays();
			glBindVertexArray(vao);
			glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, buffers[4]);
			glBufferData(GL_ELEMENT_ARRAY_BUFFER, FACES, GL_STATIC_DRAW);
			sampler = glGenSamplers();
			glSamplerParameteri(sampler, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
			glSamplerParameteri(sampler, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
			target = glGenFramebuffers();
		} catch (IOException | RuntimeException failure) {
			close();
			throw failure;
		} finally {
			glBindVertexArray(oldVao);
		}
	}

	public static boolean supported() {
		return GL.getCapabilities().OpenGL43 && glGetInteger(GL_MAX_COMPUTE_SHADER_STORAGE_BLOCKS) >= 7
				&& glGetInteger(GL_MAX_VERTEX_SHADER_STORAGE_BLOCKS) >= 4;
	}

	static GrainBatch prepare(int budget) throws IOException {
		var batch = new GrainBatch(budget);
		try {
			batch.warmUp();
			return batch;
		} catch (RuntimeException | Error failure) {
			batch.close();
			throw failure;
		}
	}

	private static int program(String... files) throws IOException {
		int program = glCreateProgram();
		try {
			for (String name : files) {
				int type = name.endsWith("comp") ? GL_COMPUTE_SHADER : name.endsWith("vert") ? GL_VERTEX_SHADER : GL_FRAGMENT_SHADER;
				try (var stream = GrainBatch.class.getResourceAsStream("/assets/yearecho/shaders/granular/" + name)) {
					if (stream == null) {
						throw new IOException("Missing " + name);
					}
					int shader = glCreateShader(type);
					try {
						String source = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
						if (source.contains("#include world")) {
							try (var include = GrainBatch.class.getResourceAsStream("/assets/yearecho/shaders/granular/world.glsl")) {
								if (include == null) {
									throw new IOException("Missing world.glsl");
								}
								source = source.replace("#include world", new String(include.readAllBytes(), StandardCharsets.UTF_8));
							}
						}
						glShaderSource(shader, source);
						glCompileShader(shader);
						if (glGetShaderi(shader, GL_COMPILE_STATUS) == 0) {
							throw new IOException(name + glGetShaderInfoLog(shader));
						}
						glAttachShader(program, shader);
					} finally {
						glDeleteShader(shader);
					}
				}
			}
			glLinkProgram(program);
			if (glGetProgrami(program, GL_LINK_STATUS) == 0) {
				throw new IOException(glGetProgramInfoLog(program));
			}
			return program;
		} catch (IOException | RuntimeException failure) {
			glDeleteProgram(program);
			throw failure;
		}
	}

	private static void enable(int feature, boolean enabled) {
		if (enabled) {
			glEnable(feature);
		} else {
			glDisable(feature);
		}
	}

	boolean advanced() {
		return advanced;
	}

	private boolean reserve(Track track, int required) {
		var entries = history.values().iterator();
		while (maxPages - pages + free.size() < required - track.used) {
			if (!entries.hasNext()) {
				return false;
			}
			Track expired = entries.next();
			if (expired == track || expired.seen == frame) {
				continue;
			}
			while (expired.used > 0) {
				free.add(expired.slots[--expired.used]);
			}
			entries.remove();
		}
		while (track.used < required) {
			track.slots[track.used++] = free.isEmpty() ? pages++ : free.removeFirst();
		}
		return true;
	}

	// 驱动可能将编译推迟到首次采样、间接绘制积雪或绘制地面阴影时。
	private void warmUp() {
		int oldTexture = glGetInteger(GL_TEXTURE_BINDING_2D);
		int atlas = glGenTextures(), color = glGenTextures(), depth = glGenTextures();
		try {
			glBindTexture(GL_TEXTURE_2D, atlas);
			glTexStorage2D(GL_TEXTURE_2D, 1, GL_RGBA8, 1, 1);
			glBindTexture(GL_TEXTURE_2D, color);
			glTexStorage2D(GL_TEXTURE_2D, 1, GL_RGBA8, 1, 1);
			glBindTexture(GL_TEXTURE_2D, depth);
			glTexStorage2D(GL_TEXTURE_2D, 1, GL_DEPTH_COMPONENT24, 1, 1);
			float[] identity = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
			lightmap(atlas);
			for (boolean snow : new boolean[]{false, true}) {
				world(new float[10], 10);
				add(0, Math.min(2, limit), WORLD, 0, 0, 0, 0, 0, 0, 1, 0, 0, 1, 1, 1, snow);
				appearance(1, 8, 32);
				requestSample(true, true);
				render(identity, atlas, (float) STEP, color, depth, 1, 1);
				reset();
			}
		} finally {
			lightmap(0);
			glBindTexture(GL_TEXTURE_2D, oldTexture);
			glDeleteTextures(atlas);
			glDeleteTextures(color);
			glDeleteTextures(depth);
		}
	}

	public boolean add(int id, int units, int mode, float east, float up, float south,
	                   float qx, float qy, float qz, float qw, float u0, float v0, float u1, float v1,
	                   float light, boolean snow) {
		return add(id, units, mode, east, up, south, qx, qy, qz, qw, u0, v0, u1, v1, light, snow,
				east, up, south, 0, -1, 0, 0, 0, null, 0);
	}

	public boolean add(int id, int units, int mode, float east, float up, float south,
	                   float qx, float qy, float qz, float qw, float u0, float v0, float u1, float v1,
	                   float light, boolean snow, double worldX, double worldY, double worldZ, int revision,
	                   int source, float vx, float vy, float vz, float[] environment, int length) {
		return add(id, units, mode, east, up, south, qx, qy, qz, qw, u0, v0, u1, v1, light, snow,
				worldX, worldY, worldZ, revision, source, vx, vy, vz, environment, length, 0, false);
	}

	boolean add(int id, int units, int mode, float east, float up, float south,
	            float qx, float qy, float qz, float qw, float u0, float v0, float u1, float v1,
	            float light, boolean snow, double worldX, double worldY, double worldZ, int revision,
	            int source, float vx, float vy, float vz, float[] environment, int length, float climate, boolean idle) {
		int required = (units + PAGE - 1) / PAGE;
		if (units < 1 || units > 4096 || units > limit - count || groupCount >= MAX_GROUPS
				|| work.remaining() < required * 3 || scene.remaining() < length) {
			return false;
		}
		Track track = history.computeIfAbsent(id, ignored -> new Track());
		if (track.seen == frame) {
			return true;
		}
		if (!reserve(track, required)) {
			if (track.used == 0) {
				history.remove(id);
			}
			return false;
		}
		if (track.row != groupCount || track.seen != frame - 1 || track.revision != revision
				|| track.units != units || mode != WORLD || track.x != worldX || track.y != worldY || track.z != worldZ) {
			reusable = false;
		}
		hasSnow |= mode == WORLD && snow && units > 1;
		track.seen = frame;
		track.row = groupCount;
		track.nextUnits = units;
		track.nextMode = mode;
		track.nextRevision = revision;
		track.source = source;
		track.nextX = worldX;
		track.nextY = worldY;
		track.nextZ = worldZ;
		visible[groupCount] = track;
		boolean event = track.revision != revision;
		if (event && source != -1 && units > track.units) {
			transfers.add(track);
		}
		float dx = (float) (track.x - worldX) * 16;
		float dy = (float) (track.y - worldY) * 16;
		float dz = (float) (track.z - worldZ) * 16;
		int retained = dx * dx + dy * dy + dz * dz > 128 * 128 ? 0 : Math.min(units, track.units);
		groups.put(east).put(up).put(south).put(mode);
		groups.put(qx).put(qy).put(qz).put(qw);
		groups.put(u0).put(v0).put(u1).put(v1);
		groups.put(count).put(units).put(retained).put(track.mode);
		groups.put(light).put(snow ? 1 : 0).put(id & 0xffffff).put(mode == AIR || mode == BASIN || mode == WORLD ? rigidCount : rigidLimit);
		groups.put(dx).put(dy).put(dz).put(event ? 1 : 0);
		boolean sliding = id < -1 && mode == LOOSE && track.mode == LOOSE && retained > 0;
		groups.put(vx * 320).put(vy * 320).put(vz * 320).put(sliding ? -1 : source >= 0 ? 1 : 0);
		if (event || retained != units || !idle) {
			track.activeUntil = frame + 90;
		}
		groups.put(scene.position()).put(length).put(rigidLimit).put(frame < track.activeUntil ? climate : 2);
		groups.put(0).put(0).put(0).put(0);
		if (length > 0) {
			scene.put(environment, 0, length);
		}
		if (mode == AIR || mode == BASIN || mode == WORLD) {
			rigidCount = Math.min(rigidLimit, rigidCount + units);
		}
		for (int page = 0; page < required; page++) {
			work.put(groupCount).put(page * PAGE).put(track.slots[page] * PAGE);
		}
		tasks += required;
		count += units;
		groupCount++;
		return true;
	}

	int hardwareLimit() {
		return hardwareLimit;
	}

	int pageLimit() {
		return Math.min(maxPages, 65535);
	}

	void world(float[] values, int length) {
		hasWorld = true;
		if (scene.capacity() < length) {
			scene = MemoryUtil.memRealloc(scene, length);
		}
		scene.put(values, 0, length);
	}

	void snowImpact() {
		groups.put((groupCount - 1) * STRIDE + 27, 3f);
	}

	void restored() {
		groups.put((groupCount - 1) * STRIDE + 27, 2f);
	}

	void appearance(float scale, float detailDistance, float activeDistance) {
		int row = (groupCount - 1) * STRIDE;
		groups.put(row + 32, scale);
		groups.put(row + 33, detailDistance);
		groups.put(row + 34, activeDistance);
	}

	void clearLoose(boolean fade) {
		groups.put((groupCount - 1) * STRIDE + 31, fade ? -2 : -1);
		reusable = false;
	}

	void gravel() {
		groups.put((groupCount - 1) * STRIDE + 29, -1f);
	}

	// 高频采样只记录覆盖情况，定期存档时再打包带符号的坐标。
	boolean requestSample() {
		return requestSample(false);
	}

	boolean requestSample(boolean positions) {
		return requestSample(positions, false);
	}

	boolean requestSample(boolean positions, boolean bounds) {
		if (fence != 0 || count == 0) {
			return false;
		}
		measureBounds = bounds;
		sampleRequested = true;
		capturePositions = positions;
		return true;
	}

	private void stage(float[] matrix) {
		lastCount = count;
		if (!sampleRequested) {
			return;
		}
		sampleRequested = false;
		if (staging == 0) {
			staging = glGenBuffers();
		}
		stagedCount = COVERAGE_WORDS + groupCount * 3;
		int positionOffset = capturePositions ? stagedCount : 0;
		if (capturePositions) {
			stagedCount += count * 2;
		}
		int boundsOffset = measureBounds ? stagedCount : 0;
		if (measureBounds) {
			stagedCount += 8;
		}
		glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 4, staging);
		if (stagedCount > stagingCapacity) {
			stagingCapacity = Math.min(COVERAGE_WORDS + MAX_GROUPS * 3 + hardwareLimit * 2 + 8,
					Integer.highestOneBit(stagedCount - 1) * 2);
			glBufferData(GL_SHADER_STORAGE_BUFFER, stagingCapacity * 4L, GL_STREAM_READ);
		}
		glClearBufferSubData(GL_SHADER_STORAGE_BUFFER, GL_R32UI, 0, stagedCount * 4L, GL_RED_INTEGER, GL_UNSIGNED_INT, (IntBuffer) null);
		glUseProgram(coverage);
		if (measureBounds) {
			glUniformMatrix4fv(coverageMatrixUniform, false, matrix);
		}
		glUniform1i(boundsUniform, boundsOffset);
		glUniform1i(positionUniform, positionOffset);
		glDispatchCompute(tasks, 1, 1);
		glMemoryBarrier(GL_BUFFER_UPDATE_BARRIER_BIT);
		glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 4, buffers[5]);
		fence = glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
	}

	void cancelSample() {
		if (fence != 0) {
			glDeleteSync(fence);
		}
		fence = 0;
		sampleRequested = false;
	}

	IntBuffer pollSample() {
		if (fence == 0) {
			return null;
		}
		int status = glClientWaitSync(fence, 0, 0);
		if (status == GL_TIMEOUT_EXPIRED) {
			return null;
		}
		glDeleteSync(fence);
		fence = 0;
		if (status == GL_WAIT_FAILED) {
			throw new IllegalStateException("Particle staging fence failed");
		}
		int old = glGetInteger(GL_COPY_READ_BUFFER);
		try {
			if (sampled == null) {
				sampled = MemoryUtil.memAllocInt(stagedCount);
			}
			if (sampled.capacity() < stagedCount) {
				sampled = MemoryUtil.memRealloc(sampled, stagedCount);
			}
			sampled.clear().limit(stagedCount);
			glBindBuffer(GL_COPY_READ_BUFFER, staging);
			glGetBufferSubData(GL_COPY_READ_BUFFER, 0, sampled);
			return sampled;
		} finally {
			glBindBuffer(GL_COPY_READ_BUFFER, old);
		}
	}

	// 切换渲染后端时只移交最近绘制的有限数量的姿态，随后释放 GPU 缓冲区。
	float[] fallbackSnapshot() {
		int count = Math.min(lastCount, 16384);
		float[] result = new float[count * 8];
		if (count == 0) {
			return result;
		}
		int old = glGetInteger(GL_COPY_READ_BUFFER);
		try {
			glMemoryBarrier(GL_BUFFER_UPDATE_BARRIER_BIT);
			glBindBuffer(GL_COPY_READ_BUFFER, buffers[3]);
			glGetBufferSubData(GL_COPY_READ_BUFFER, (lastCount - count) * 32L, result);
		} finally {
			glBindBuffer(GL_COPY_READ_BUFFER, old);
		}
		return result;
	}

	void release(int id) {
		Track old = history.remove(id);
		if (old != null) {
			while (old.used > 0) {
				free.add(old.slots[--old.used]);
			}
		}
	}

	private void allocate() {
		if (pages > allocatedPages) {
			int next = Math.min(maxPages, Integer.highestOneBit(Math.max(16, pages - 1)) * 2);
			int replacement = glGenBuffers();
			glBindBuffer(GL_COPY_WRITE_BUFFER, replacement);
			long bytes = (long) next * PAGE * STATE_BYTES;
			glBufferData(GL_COPY_WRITE_BUFFER, bytes, GL_DYNAMIC_COPY);
			if (glGetBufferParameteri64(GL_COPY_WRITE_BUFFER, GL_BUFFER_SIZE) != bytes) {
				glDeleteBuffers(replacement);
				throw new IllegalStateException("Granular history allocation failed");
			}
			if (allocatedPages > 0) {
				glBindBuffer(GL_COPY_READ_BUFFER, buffers[2]);
				glCopyBufferSubData(GL_COPY_READ_BUFFER, GL_COPY_WRITE_BUFFER, 0, 0, (long) allocatedPages * PAGE * STATE_BYTES);
			}
			glDeleteBuffers(buffers[2]);
			buffers[2] = replacement;
			allocatedPages = next;
		}
		if (count <= capacity) {
			return;
		}
		capacity = Math.min(limit, Integer.highestOneBit(Math.max(count - 1, 2048)) * 2);
		hashSize = Integer.highestOneBit(Math.max(4096, capacity - 1)) * 2;
		allocateBuffer(3, capacity * 32L);
		allocateBuffer(5, 32768L + capacity * 96L);
		allocateBuffer(7, hashSize * 8L);
	}

	private void allocateBuffer(int index, long bytes) {
		glBindBuffer(GL_SHADER_STORAGE_BUFFER, buffers[index]);
		glBufferData(GL_SHADER_STORAGE_BUFFER, bytes, GL_DYNAMIC_COPY);
		if (glGetBufferParameteri64(GL_SHADER_STORAGE_BUFFER, GL_BUFFER_SIZE) != bytes) {
			throw new IllegalStateException("Granular working buffer allocation failed");
		}
	}

	// 调度计算前先搬移历史数据，避免拆分或合并时覆盖输入颗粒。
	private void transfer(Track to) {
		Track from = history.get(to.source);
		if (from == null || from == to || from.units == 0) {
			return;
		}
		int retained = from.seen == frame ? from.nextUnits : 0;
		int moved = Math.min(to.nextUnits - to.units, from.units - retained);
		if (moved <= 0) {
			return;
		}
		int offset = to.row * STRIDE;
		groups.put(offset + 32, (float) (from.x - to.nextX) * 16);
		groups.put(offset + 33, (float) (from.y - to.nextY) * 16);
		groups.put(offset + 34, (float) (from.z - to.nextZ) * 16);
		groups.put(offset + 35, moved);
		glBindBuffer(GL_COPY_READ_BUFFER, buffers[2]);
		glBindBuffer(GL_COPY_WRITE_BUFFER, buffers[2]);
		int src = from.units - moved, dst = to.units;
		from.units -= moved;
		while (moved > 0) {
			int amount = Math.min(moved, PAGE - Math.max(src % PAGE, dst % PAGE));
			long begin = (long) from.slots[src / PAGE] * PAGE + src % PAGE;
			long end = (long) to.slots[dst / PAGE] * PAGE + dst % PAGE;
			glCopyBufferSubData(GL_COPY_READ_BUFFER, GL_COPY_WRITE_BUFFER, begin * STATE_BYTES, end * STATE_BYTES, (long) amount * STATE_BYTES);
			src += amount;
			dst += amount;
			moved -= amount;
		}
	}

	void quality(int budget, int detail) {
		limit = Math.min(hardwareLimit, budget);
		rigidLimit = Math.min(8192, 128 << (detail - 1));
		int floats = Math.min(4_194_304, Math.max(65536, limit * 4));
		if (scene.capacity() < floats) {
			scene = MemoryUtil.memRealloc(scene, floats);
		}
	}

	public void lightmap(int texture) {
		lightmap = texture;
	}

	private void simulate(float seconds) {
		glMemoryBarrier(GL_BUFFER_UPDATE_BARRIER_BIT);
		allocate();
		for (Track track : transfers) {
			transfer(track);
		}
		glBindBuffer(GL_SHADER_STORAGE_BUFFER, buffers[0]);
		glBufferData(GL_SHADER_STORAGE_BUFFER, groups.flip(), GL_STREAM_DRAW);
		boolean samePages = reusable && previousWorld && previousGroups == groupCount;
		if (!samePages) {
			glBindBuffer(GL_SHADER_STORAGE_BUFFER, buffers[1]);
			glBufferData(GL_SHADER_STORAGE_BUFFER, work.flip(), GL_STREAM_DRAW);
		}
		glBindBuffer(GL_SHADER_STORAGE_BUFFER, buffers[6]);
		if (scene.position() == 0) {
			scene.put(0);
		}
		glBufferData(GL_SHADER_STORAGE_BUFFER, scene.flip(), GL_STREAM_DRAW);
		for (int slot = 0; slot < 7; slot++) {
			glBindBufferBase(GL_SHADER_STORAGE_BUFFER, slot, buffers[slot < 4 ? slot : slot + 1]);
		}
		// 本帧没有推进模拟且世界分组未变时，可以复用上一帧的实例缓冲区。
		boolean cached = samePages && scene.get(5) == 0;
		previousWorld = hasWorld;
		previousGroups = groupCount;
		remainder += Math.min(0.075, Math.max(0, seconds));
		int steps = (int) (remainder / STEP);
		advanced = steps > 0;
		remainder -= steps * STEP;
		if (steps == 0 && cached) {
			for (int i = 0; i < groupCount; i++) {
				visible[i] = null;
			}
			return;
		}
		glUseProgram(compute);
		glUniform1i(gridUniform, hashSize - 1);
		glUniform1f(deltaUniform, steps > 0 ? (float) STEP : 0);
		glProgramUniform1i(contacts, contactGridUniform, hashSize - 1);
		glProgramUniform1i(contacts, activeCountUniform, count);
		for (int step = 0; step < Math.max(steps, 1); step++) {
			glUniform1i(substepUniform, step);
			if (steps > 0) {
				glMemoryBarrier(GL_BUFFER_UPDATE_BARRIER_BIT);
				glClearBufferData(GL_SHADER_STORAGE_BUFFER, GL_R32I, GL_RED_INTEGER, GL_INT, (IntBuffer) null);
			}
			dispatch(0);
			if (steps == 0) {
				break;
			}
			glUseProgram(contacts);
			for (int pass = 1; pass >= 0; pass--) {
				glUniform1i(countOnlyUniform, pass);
				glDispatchCompute((count + PAGE - 1) / PAGE, 1, 1);
				glMemoryBarrier(GL_SHADER_STORAGE_BARRIER_BIT);
			}
			glUseProgram(compute);
			dispatch(1);
		}
		lastRigidCount = rigidCount;
		for (int index = 0; index < groupCount; index++) {
			Track track = visible[index];
			track.commit();
			while (track.used > (track.units + PAGE - 1) / PAGE) {
				free.add(track.slots[--track.used]);
			}
			visible[index] = null;
		}
	}

	private void dispatch(int phase) {
		glUniform1i(phaseUniform, phase);
		glDispatchCompute(tasks, 1, 1);
		glMemoryBarrier(GL_SHADER_STORAGE_BARRIER_BIT);
	}

	public int size() {
		return count;
	}

	public int lastRigidCount() {
		return lastRigidCount;
	}

	private void endFrame() {
		// 短暂保留刚离开视野的分组以便快速转身，同时限制长期运行时滞留的实体引用数。
		if ((frame & 63) == 0) {
			var entries = history.values().iterator();
			while (entries.hasNext()) {
				Track track = entries.next();
				if (frame - track.seen <= 600) {
					continue;
				}
				while (track.used > 0) {
					free.add(track.slots[--track.used]);
				}
				entries.remove();
			}
		}
		frame++;
		groups.clear();
		work.clear();
		scene.clear();
		transfers.clear();
		count = groupCount = tasks = rigidCount = 0;
		hasWorld = hasSnow = false;
		reusable = true;
	}

	public void reset() {
		cancelSample();
		previousWorld = false;
		endFrame();
		lastRigidCount = pages = 0;
		lastCount = 0;
		advanced = false;
		remainder = 0;
		history.clear();
		free.clear();
	}

	// 模拟和存档采样完成后，再为可见的积雪颗粒配对。
	// 此时可复用接触计算的工作区，存放绘制命令和每粒 16 字节的记录。
	private void drawJoined() {
		int oldIndirect = glGetInteger(GL_DRAW_INDIRECT_BUFFER_BINDING);
		try {
			glBindBuffer(GL_DRAW_INDIRECT_BUFFER, buffers[5]);
			glMemoryBarrier(GL_BUFFER_UPDATE_BARRIER_BIT);
			glClearBufferSubData(GL_DRAW_INDIRECT_BUFFER, GL_R32UI, 0, 20, GL_RED_INTEGER, GL_UNSIGNED_INT, (IntBuffer) null);
			glUseProgram(join);
			glDispatchCompute(tasks, 1, 1);
			glMemoryBarrier(GL_SHADER_STORAGE_BARRIER_BIT | GL_COMMAND_BARRIER_BIT);
			glUseProgram(draw);
			glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 3, buffers[5]);
			glDrawElementsIndirect(GL_TRIANGLES, GL_UNSIGNED_INT, 0L);
		} finally {
			glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 3, buffers[3]);
			glBindBuffer(GL_DRAW_INDIRECT_BUFFER, oldIndirect);
		}
	}

	public void render(float[] matrix, int atlas, float seconds, int color, int depth, int width, int height) {
		render(matrix, atlas, seconds, color, depth, width, height, true);
	}

	void render(float[] matrix, int atlas, float seconds, int color, int depth, int width, int height, boolean drawScene) {
		if (count == 0) {
			endFrame();
			return;
		}
		int oldRead = glGetInteger(GL_COPY_READ_BUFFER), oldWrite = glGetInteger(GL_COPY_WRITE_BUFFER);
		int oldProgram = glGetInteger(GL_CURRENT_PROGRAM), oldVao = glGetInteger(GL_VERTEX_ARRAY_BINDING);
		int oldStorage = glGetInteger(GL_SHADER_STORAGE_BUFFER_BINDING), oldActive = glGetInteger(GL_ACTIVE_TEXTURE);
		int oldTarget = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
		boolean test = glIsEnabled(GL_DEPTH_TEST), mask = glGetBoolean(GL_DEPTH_WRITEMASK), blend = glIsEnabled(GL_BLEND);
		boolean cull = glIsEnabled(GL_CULL_FACE);
		int[] viewport = new int[4];
		glGetIntegerv(GL_VIEWPORT, viewport);
		glActiveTexture(GL_TEXTURE1);
		int oldLight = glGetInteger(GL_TEXTURE_BINDING_2D), oldLightSampler = glGetInteger(GL_SAMPLER_BINDING);
		glActiveTexture(GL_TEXTURE0);
		int oldTexture = glGetInteger(GL_TEXTURE_BINDING_2D), oldSampler = glGetInteger(GL_SAMPLER_BINDING);
		for (int slot = 0; slot < oldBuffers.length; slot++) {
			oldBuffers[slot] = glGetIntegeri(GL_SHADER_STORAGE_BUFFER_BINDING, slot);
			if (oldBuffers[slot] != 0) {
				offsets[slot] = glGetInteger64i(GL_SHADER_STORAGE_BUFFER_START, slot);
				sizes[slot] = glGetInteger64i(GL_SHADER_STORAGE_BUFFER_SIZE, slot);
			}
		}
		try {
			simulate(seconds);
			stage(matrix);
			if (!drawScene) {
				return;
			}
			drawParticles(matrix, atlas, color, depth, width, height);
		} finally {
			glBindBuffer(GL_COPY_READ_BUFFER, oldRead);
			glBindBuffer(GL_COPY_WRITE_BUFFER, oldWrite);
			glActiveTexture(GL_TEXTURE1);
			glBindTexture(GL_TEXTURE_2D, oldLight);
			glBindSampler(1, oldLightSampler);
			glActiveTexture(GL_TEXTURE0);
			glBindVertexArray(oldVao);
			glUseProgram(oldProgram);
			glBindTexture(GL_TEXTURE_2D, oldTexture);
			glBindSampler(0, oldSampler);
			glActiveTexture(oldActive);
			glDepthMask(mask);
			enable(GL_DEPTH_TEST, test);
			enable(GL_BLEND, blend);
			enable(GL_CULL_FACE, cull);
			if (color != 0) {
				glBindFramebuffer(GL_DRAW_FRAMEBUFFER, oldTarget);
				glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
			}
			for (int slot = 0; slot < oldBuffers.length; slot++) {
				if (oldBuffers[slot] != 0 && sizes[slot] > 0) {
					glBindBufferRange(GL_SHADER_STORAGE_BUFFER, slot, oldBuffers[slot], offsets[slot], sizes[slot]);
				} else {
					glBindBufferBase(GL_SHADER_STORAGE_BUFFER, slot, oldBuffers[slot]);
				}
			}
			glBindBuffer(GL_SHADER_STORAGE_BUFFER, oldStorage);
			endFrame();
		}
	}

	private void drawParticles(float[] matrix, int atlas, int color, int depth, int width, int height) {
		if (color != 0) {
			glBindFramebuffer(GL_DRAW_FRAMEBUFFER, target);
			glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, color, 0);
			glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, depth, 0);
			if (glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
				throw new IllegalStateException("Scene framebuffer unavailable");
			}
			glViewport(0, 0, width, height);
		}
		glUseProgram(draw);
		glUniform1i(lightmapUniform, lightmap != 0 ? 1 : 0);
		glUniform1f(alphaUniform, (float) (remainder / STEP));
		glActiveTexture(GL_TEXTURE1);
		glBindTexture(GL_TEXTURE_2D, lightmap);
		glBindSampler(1, sampler);
		glActiveTexture(GL_TEXTURE0);
		glUniformMatrix4fv(matrixUniform, false, matrix);
		glBindTexture(GL_TEXTURE_2D, atlas);
		glBindSampler(0, sampler);
		glEnable(GL_DEPTH_TEST);
		glDepthMask(true);
		glDisable(GL_BLEND);
		glEnable(GL_CULL_FACE);
		glBindVertexArray(vao);
		glUniform1i(contactPassUniform, 0);
		glUniform1i(joinedUniform, hasSnow ? 1 : 0);
		if (hasSnow) {
			drawJoined();
		} else {
			glDrawElementsInstanced(GL_TRIANGLES, 36, GL_UNSIGNED_INT, 0L, count);
		}
		if (hasWorld) {
			glUniform1i(joinedUniform, 0);
			int src = glGetInteger(GL_BLEND_SRC_RGB), dst = glGetInteger(GL_BLEND_DST_RGB);
			int srcAlpha = glGetInteger(GL_BLEND_SRC_ALPHA), dstAlpha = glGetInteger(GL_BLEND_DST_ALPHA);
			glEnable(GL_BLEND);
			glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ZERO, GL_ONE);
			glDepthMask(false);
			glUniform1i(contactPassUniform, 1);
			glDrawArraysInstanced(GL_TRIANGLES, 0, 6, count);
			glBlendFuncSeparate(src, dst, srcAlpha, dstAlpha);
		}
	}

	@Override
	public void close() {
		if (fence != 0) {
			glDeleteSync(fence);
		}
		if (staging != 0) {
			glDeleteBuffers(staging);
		}
		if (sampled != null) {
			MemoryUtil.memFree(sampled);
		}
		if (groups != null) {
			MemoryUtil.memFree(groups);
		}
		if (work != null) {
			MemoryUtil.memFree(work);
		}
		if (scene != null) {
			MemoryUtil.memFree(scene);
		}
		scene = null;
		work = null;
		groups = null;
		glDeleteBuffers(buffers);
		glDeleteVertexArrays(vao);
		glDeleteFramebuffers(target);
		glDeleteSamplers(sampler);
		if (compute != 0) {
			glDeleteProgram(compute);
		}
		if (contacts != 0) {
			glDeleteProgram(contacts);
		}
		if (coverage != 0) {
			glDeleteProgram(coverage);
		}
		if (join != 0) {
			glDeleteProgram(join);
		}
		if (draw != 0) {
			glDeleteProgram(draw);
		}
	}

	// 剔除、绘制顺序变化和工作缓冲区扩容都不改变 GPU 分页的对应关系。
	private static class Track {
		final int[] slots = new int[4096 / PAGE];
		int used, units, mode, revision, seen = -1, row, nextUnits, nextMode, nextRevision, source;
		int activeUntil;
		double x, y, z, nextX, nextY, nextZ;

		void commit() {
			x = nextX;
			y = nextY;
			z = nextZ;
			units = nextUnits;
			mode = nextMode;
			revision = nextRevision;
		}
	}
}
