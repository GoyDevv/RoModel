#ifndef ROMODEL_NO_JNI
#include <jni.h>
#endif

#include <algorithm>
#include <cmath>
#include <cstddef>
#include <cstdint>
#include <cstring>
#include <limits>
#include <numeric>
#include <string>
#include <unordered_map>
#include <utility>
#include <vector>

#ifdef __ANDROID__
#include <android/log.h>
#define ROMODEL_LOG_TAG "RoModelNative"
#define ROMODEL_LOGI(...) __android_log_print(ANDROID_LOG_INFO, ROMODEL_LOG_TAG, __VA_ARGS__)
#else
#define ROMODEL_LOGI(...) ((void)0)
#endif

namespace romodel {

constexpr float kEpsilon = 1e-6f;
constexpr float kHalfPi = 1.57079632679489661923f;
constexpr float kTwoPi = 6.28318530717958647692f;

// Brush IDs synchronized with NativeMeshEngine.kt & SculptBrush enum
constexpr int kBrushGrab = 0;
constexpr int kBrushInflate = 1;
constexpr int kBrushSmooth = 2;
constexpr int kBrushCrease = 3;
constexpr int kBrushFlatten = 4;
constexpr int kBrushDraw = 5;
constexpr int kBrushClay = 6;
constexpr int kBrushClayStrips = 7;
constexpr int kBrushPinch = 8;
constexpr int kBrushScrape = 9;
constexpr int kBrushLayer = 10;
constexpr int kBrushTwist = 11;
constexpr int kBrushSnakeHook = 12;
constexpr int kBrushMask = 13;

// Falloff IDs synchronized with NativeMeshEngine.kt & SculptFalloff enum
constexpr int kFalloffSmooth = 0;
constexpr int kFalloffSharp = 1;
constexpr int kFalloffConstant = 2;
constexpr int kFalloffLinear = 3;
constexpr int kFalloffRoot = 4;
constexpr int kFalloffSphere = 5;

// Symmetry bit flags
constexpr int kSymX = 1 << 0;
constexpr int kSymY = 1 << 1;
constexpr int kSymZ = 1 << 2;

struct Vec3 {
    float x;
    float y;
    float z;

    Vec3() : x(0.0f), y(0.0f), z(0.0f) {}
    Vec3(float x_, float y_, float z_) : x(x_), y(y_), z(z_) {}

    Vec3 operator+(const Vec3& o) const { return {x + o.x, y + o.y, z + o.z}; }
    Vec3 operator-(const Vec3& o) const { return {x - o.x, y - o.y, z - o.z}; }
    Vec3 operator*(float s) const { return {x * s, y * s, z * s}; }
    Vec3 operator/(float s) const { return {x / s, y / s, z / s}; }
    Vec3 operator-() const { return {-x, -y, -z}; }

    Vec3& operator+=(const Vec3& o) {
        x += o.x;
        y += o.y;
        z += o.z;
        return *this;
    }

    Vec3& operator-=(const Vec3& o) {
        x -= o.x;
        y -= o.y;
        z -= o.z;
        return *this;
    }
};

inline float dot(const Vec3& a, const Vec3& b) {
    return a.x * b.x + a.y * b.y + a.z * b.z;
}

inline Vec3 cross(const Vec3& a, const Vec3& b) {
    return {
        a.y * b.z - a.z * b.y,
        a.z * b.x - a.x * b.z,
        a.x * b.y - a.y * b.x
    };
}

inline float lengthSq(const Vec3& v) {
    return dot(v, v);
}

inline float length(const Vec3& v) {
    return std::sqrt(lengthSq(v));
}

inline bool isFiniteVec3(const Vec3& v) {
    return std::isfinite(v.x) && std::isfinite(v.y) && std::isfinite(v.z);
}

inline Vec3 normalizeOrFallback(const Vec3& v, const Vec3& fallback = {0.0f, 1.0f, 0.0f}) {
    const float lenSq = lengthSq(v);
    if (!std::isfinite(lenSq) || lenSq <= 1e-12f) {
        return fallback;
    }
    const float invLen = 1.0f / std::sqrt(lenSq);
    return {v.x * invLen, v.y * invLen, v.z * invLen};
}

inline float clampf(float value, float lo, float hi) {
    return std::max(lo, std::min(hi, value));
}

inline Vec3 rotateAroundY(const Vec3& v, float cosA, float sinA) {
    return {
        v.x * cosA + v.z * sinA,
        v.y,
        -v.x * sinA + v.z * cosA
    };
}

inline float evalFalloff(float dist, float radius, int falloffType) {
    if (dist >= radius || radius <= kEpsilon) {
        return 0.0f;
    }
    const float u = clampf(dist / radius, 0.0f, 1.0f);
    const float inv = 1.0f - u;
    switch (falloffType) {
        case kFalloffSharp:
            return inv * inv * inv;
        case kFalloffConstant:
            return 1.0f;
        case kFalloffLinear:
            return inv;
        case kFalloffRoot:
            return std::sqrt(std::max(0.0f, 1.0f - u * u));
        case kFalloffSphere:
            return std::cos(u * kHalfPi);
        case kFalloffSmooth:
        default:
            return 1.0f - (u * u * (3.0f - 2.0f * u));
    }
}

struct AABB {
    Vec3 min;
    Vec3 max;

    AABB()
        : min(std::numeric_limits<float>::infinity(),
              std::numeric_limits<float>::infinity(),
              std::numeric_limits<float>::infinity()),
          max(-std::numeric_limits<float>::infinity(),
              -std::numeric_limits<float>::infinity(),
              -std::numeric_limits<float>::infinity()) {}

    AABB(const Vec3& mn, const Vec3& mx) : min(mn), max(mx) {}

    void expand(const Vec3& p) {
        if (p.x < min.x) min.x = p.x;
        if (p.y < min.y) min.y = p.y;
        if (p.z < min.z) min.z = p.z;
        if (p.x > max.x) max.x = p.x;
        if (p.y > max.y) max.y = p.y;
        if (p.z > max.z) max.z = p.z;
    }

    void expand(const AABB& b) {
        expand(b.min);
        expand(b.max);
    }

    bool overlapsSphere(const Vec3& center, float radiusSq) const {
        float dSq = 0.0f;
        if (center.x < min.x) { const float d = min.x - center.x; dSq += d * d; }
        else if (center.x > max.x) { const float d = center.x - max.x; dSq += d * d; }
        if (center.y < min.y) { const float d = min.y - center.y; dSq += d * d; }
        else if (center.y > max.y) { const float d = center.y - max.y; dSq += d * d; }
        if (center.z < min.z) { const float d = min.z - center.z; dSq += d * d; }
        else if (center.z > max.z) { const float d = center.z - max.z; dSq += d * d; }
        return dSq <= radiusSq;
    }

    bool intersectRay(const Vec3& orig, const Vec3& invDir, float maxT, float& outTMin) const {
        float t1 = (min.x - orig.x) * invDir.x;
        float t2 = (max.x - orig.x) * invDir.x;
        float tMin = std::min(t1, t2);
        float tMax = std::max(t1, t2);

        t1 = (min.y - orig.y) * invDir.y;
        t2 = (max.y - orig.y) * invDir.y;
        tMin = std::max(tMin, std::min(t1, t2));
        tMax = std::min(tMax, std::max(t1, t2));

        t1 = (min.z - orig.z) * invDir.z;
        t2 = (max.z - orig.z) * invDir.z;
        tMin = std::max(tMin, std::min(t1, t2));
        tMax = std::min(tMax, std::max(t1, t2));

        if (tMax < 0.0f || tMin > tMax || tMin > maxT) {
            return false;
        }
        outTMin = std::max(tMin, 0.0f);
        return true;
    }
};

inline Vec3 safeInvDir(const Vec3& d) {
    auto inv = [](float c) -> float {
        return (std::fabs(c) > 1e-12f) ? (1.0f / c) : (c >= 0.0f ? 1e30f : -1e30f);
    };
    return {inv(d.x), inv(d.y), inv(d.z)};
}

// Double-sided Möller–Trumbore ray-triangle intersection.
inline bool intersectRayTriangle(
    const Vec3& orig,
    const Vec3& dir,
    const Vec3& v0,
    const Vec3& v1,
    const Vec3& v2,
    float& outT
) {
    const Vec3 edge1 = v1 - v0;
    const Vec3 edge2 = v2 - v0;
    const Vec3 pvec = cross(dir, edge2);
    const float det = dot(edge1, pvec);

    if (std::fabs(det) < kEpsilon) {
        return false;
    }

    const float invDet = 1.0f / det;
    const Vec3 tvec = orig - v0;
    const float u = dot(tvec, pvec) * invDet;
    if (u < -kEpsilon || u > 1.0f + kEpsilon) {
        return false;
    }

    const Vec3 qvec = cross(tvec, edge1);
    const float v = dot(dir, qvec) * invDet;
    if (v < -kEpsilon || (u + v) > 1.0f + kEpsilon) {
        return false;
    }

    const float t = dot(edge2, qvec) * invDet;
    if (t < 0.0f) {
        return false;
    }

    outT = t;
    return true;
}

// Compact spatial hash key for O(N) vertex welding and smoothing.
struct CellKey {
    int32_t x;
    int32_t y;
    int32_t z;

    bool operator==(const CellKey& o) const {
        return x == o.x && y == o.y && z == o.z;
    }
};

struct CellKeyHash {
    std::size_t operator()(const CellKey& k) const noexcept {
        uint64_t h = static_cast<uint64_t>(static_cast<uint32_t>(k.x)) * 0x9E3779B185EBCA87ULL;
        h ^= static_cast<uint64_t>(static_cast<uint32_t>(k.y)) * 0xC2B2AE3D27D4EB4FULL;
        h ^= static_cast<uint64_t>(static_cast<uint32_t>(k.z)) * 0x165667B19E3779F9ULL;
        h ^= (h >> 29);
        return static_cast<std::size_t>(h);
    }
};

inline const char* detectAbiName() {
#if defined(__aarch64__)
    return "arm64-v8a";
#elif defined(__arm__)
    return "armeabi-v7a";
#elif defined(__x86_64__)
    return "x86_64";
#elif defined(__i386__)
    return "x86";
#elif defined(__riscv)
    return "riscv64";
#else
    return "unknown-abi";
#endif
}

struct BvhNode {
    AABB bounds;
    uint32_t leftOrFirst = 0;   // If triCount > 0: index into bvhTriOrder; else left child node index
    uint32_t triCount = 0;      // 0 = internal node, >0 = leaf
};

struct GrabVertexState {
    uint32_t vertIdx;
    float weight;
    Vec3 offset;
};

struct DabTarget {
    Vec3 hit;
    Vec3 strokeDir;
    float signX;
    float signY;
    float signZ;
    float cosY;
    float sinY;
};

// Persistent C++17 Sculpt & BVH Session — eliminates per-dab allocations, full-mesh scans,
// full-mesh normal recomputations, and linear raycasts.
class SculptSession {
public:
    std::vector<float> vertices;      // 3 * vertexCount
    std::vector<float> normals;       // 3 * vertexCount
    std::vector<float> mask;          // 1 * vertexCount (0 = unmasked, 1 = protected)
    std::vector<int32_t> indices;     // 3 * triangleCount

    // Face-weighted normals cache for O(dirty_area) incremental normal updates
    std::vector<float> triWeightedNormals;  // 3 * triangleCount

    // Position-welded group mapping so UV-split seams move and smooth together without tearing
    std::vector<uint32_t> weldGroup;          // vertexCount -> groupId
    std::vector<uint32_t> weldGroupOffset;    // groupCount + 1
    std::vector<uint32_t> weldGroupVerts;     // concatenated vertex indices per group

    // CSR vertex -> incident triangles (for dirty-region normal recomputation)
    std::vector<uint32_t> vertTriOffset;
    std::vector<uint32_t> vertTriData;

    // CSR weldGroup -> unique 1-ring neighboring weldGroups (for O(area) Laplacian/Taubin smooth)
    std::vector<uint32_t> groupAdjOffset;
    std::vector<uint32_t> groupAdjData;

    // Stroke baseline snapshots for non-drifting Grab / Layer / Snake Hook
    std::vector<float> strokeStartVertices;
    std::vector<float> strokeStartNormals;
    std::vector<std::vector<GrabVertexState>> strokeGrabSets;
    std::vector<DabTarget> strokeDabOrigins;
    bool strokeActive = false;

    // BVH acceleration structures
    std::vector<BvhNode> bvhNodes;
    std::vector<uint32_t> bvhTriOrder;
    std::vector<AABB> triBounds;
    bool bvhDirty = false;
    bool bvhNeedsRebuild = true;

    // Reusable per-dab scratch buffers (stamp-based, zero memset/alloc per dab)
    std::vector<uint32_t> vertStamp;
    std::vector<uint32_t> triStamp;
    std::vector<uint32_t> groupStamp;
    uint32_t currentVertStamp = 1;
    uint32_t currentTriStamp = 1;
    uint32_t currentGroupStamp = 1;

    std::vector<uint32_t> queryTrisScratch;
    std::vector<uint32_t> affectedVertsScratch;
    std::vector<float> affectedWeightsScratch;
    std::vector<uint32_t> dirtyVertsScratch;
    std::vector<uint32_t> dirtyGroupsScratch;
    std::vector<uint32_t> dirtyTrisScratch;
    std::vector<Vec3> smoothTargetScratch;
    std::vector<Vec3> taubinScratchA;
    std::vector<Vec3> taubinScratchB;
    std::vector<DabTarget> targetsScratch;

    // Dynamic ray traversal stack (reused, avoids recursion overhead)
    std::vector<uint32_t> traversalStack;

    // Monotonic revision bumped whenever vertices/normals/mask change
    uint64_t revision = 1;
    std::size_t vertexCount = 0;
    std::size_t triCount = 0;
    std::size_t groupCount = 0;

    void init(
        const float* inVerts,
        std::size_t vertFloatLen,
        const int32_t* inIndices,
        std::size_t idxLen,
        const float* inNormals = nullptr,
        const float* inMask = nullptr
    ) {
        vertexCount = vertFloatLen / 3;
        triCount = idxLen / 3;
        vertices.assign(inVerts, inVerts + vertexCount * 3);
        indices.assign(inIndices, inIndices + triCount * 3);

        // Sanitize out-of-bounds indices once
        for (int32_t& idx : indices) {
            if (idx < 0 || static_cast<std::size_t>(idx) >= vertexCount) {
                idx = 0;
            }
        }

        if (inNormals != nullptr) {
            normals.assign(inNormals, inNormals + vertexCount * 3);
        } else {
            normals.assign(vertexCount * 3, 0.0f);
        }
        if (inMask != nullptr) {
            mask.assign(inMask, inMask + vertexCount);
        } else {
            mask.assign(vertexCount, 0.0f);
        }

        vertStamp.assign(vertexCount, 0);
        triStamp.assign(triCount, 0);
        currentVertStamp = 1;
        currentTriStamp = 1;
        currentGroupStamp = 1;
        strokeActive = false;

        buildTopologyAndWeldGroups();
        recomputeAllNormals();
        rebuildBvh();
        traversalStack.reserve(128);
        revision++;
    }

    void updateState(
        const float* inVerts,
        std::size_t vertFloatLen,
        const float* inNormals,
        const float* inMask
    ) {
        const std::size_t copyLen = std::min(vertFloatLen, vertexCount * 3);
        if (inVerts != nullptr) {
            std::memcpy(vertices.data(), inVerts, copyLen * sizeof(float));
        }
        if (inNormals != nullptr) {
            std::memcpy(normals.data(), inNormals, copyLen * sizeof(float));
        } else {
            recomputeAllNormals();
        }
        if (inMask != nullptr) {
            std::memcpy(mask.data(), inMask, vertexCount * sizeof(float));
        }
        strokeActive = false;
        strokeGrabSets.clear();
        bvhNeedsRebuild = true;
        bvhDirty = true;
        refreshAllFaceNormalsCache();
        revision++;
    }

    void buildTopologyAndWeldGroups() {
        // 1. Build vertex -> incident triangle CSR
        vertTriOffset.assign(vertexCount + 1, 0);
        for (std::size_t t = 0; t < triCount; ++t) {
            const std::size_t tb = t * 3;
            vertTriOffset[static_cast<std::size_t>(indices[tb]) + 1]++;
            vertTriOffset[static_cast<std::size_t>(indices[tb + 1]) + 1]++;
            vertTriOffset[static_cast<std::size_t>(indices[tb + 2]) + 1]++;
        }
        for (std::size_t v = 0; v < vertexCount; ++v) {
            vertTriOffset[v + 1] += vertTriOffset[v];
        }
        vertTriData.assign(vertTriOffset[vertexCount], 0);
        std::vector<uint32_t> writeCursor(vertTriOffset.begin(), vertTriOffset.end() - 1);
        for (std::size_t t = 0; t < triCount; ++t) {
            const std::size_t tb = t * 3;
            for (int c = 0; c < 3; ++c) {
                const uint32_t v = static_cast<uint32_t>(indices[tb + c]);
                vertTriData[writeCursor[v]++] = static_cast<uint32_t>(t);
            }
        }

        // 2. Build position-welded groups (welds UV seams cleanly)
        constexpr float kQuant = 10000.0f;
        auto quantizeCoord = [](float c) -> int32_t {
            if (!std::isfinite(c)) return 0;
            const double scaled = std::max(-2.0e9, std::min(2.0e9, static_cast<double>(c) * kQuant));
            return static_cast<int32_t>(std::llround(scaled));
        };
        std::unordered_map<CellKey, uint32_t, CellKeyHash> posMap;
        posMap.reserve(vertexCount);
        weldGroup.assign(vertexCount, 0);
        std::vector<uint32_t> groupCounts;
        groupCounts.reserve(vertexCount);

        for (std::size_t v = 0; v < vertexCount; ++v) {
            const std::size_t o = v * 3;
            const CellKey key{
                quantizeCoord(vertices[o]),
                quantizeCoord(vertices[o + 1]),
                quantizeCoord(vertices[o + 2])
            };
            auto it = posMap.find(key);
            if (it == posMap.end()) {
                const uint32_t gid = static_cast<uint32_t>(groupCounts.size());
                posMap.emplace(key, gid);
                weldGroup[v] = gid;
                groupCounts.push_back(1);
            } else {
                weldGroup[v] = it->second;
                groupCounts[it->second]++;
            }
        }

        groupCount = groupCounts.size();
        weldGroupOffset.assign(groupCount + 1, 0);
        for (std::size_t g = 0; g < groupCount; ++g) {
            weldGroupOffset[g + 1] = weldGroupOffset[g] + groupCounts[g];
        }
        weldGroupVerts.assign(vertexCount, 0);
        std::vector<uint32_t> gCursor(weldGroupOffset.begin(), weldGroupOffset.end() - 1);
        for (std::size_t v = 0; v < vertexCount; ++v) {
            const uint32_t g = weldGroup[v];
            weldGroupVerts[gCursor[g]++] = static_cast<uint32_t>(v);
        }

        groupStamp.assign(groupCount, 0);

        // 3. Build deduplicated 1-ring neighbor list over welded groups in CSR format
        std::vector<std::vector<uint32_t>> tempAdj(groupCount);
        for (std::size_t g = 0; g < groupCount; ++g) {
            tempAdj[g].reserve(8);
        }
        for (std::size_t t = 0; t < triCount; ++t) {
            const std::size_t tb = t * 3;
            const uint32_t ga = weldGroup[static_cast<std::size_t>(indices[tb])];
            const uint32_t gb = weldGroup[static_cast<std::size_t>(indices[tb + 1])];
            const uint32_t gc = weldGroup[static_cast<std::size_t>(indices[tb + 2])];
            if (ga != gb) { tempAdj[ga].push_back(gb); tempAdj[gb].push_back(ga); }
            if (gb != gc) { tempAdj[gb].push_back(gc); tempAdj[gc].push_back(gb); }
            if (gc != ga) { tempAdj[gc].push_back(ga); tempAdj[ga].push_back(gc); }
        }

        groupAdjOffset.assign(groupCount + 1, 0);
        std::size_t totalAdj = 0;
        for (std::size_t g = 0; g < groupCount; ++g) {
            auto& nbs = tempAdj[g];
            std::sort(nbs.begin(), nbs.end());
            nbs.erase(std::unique(nbs.begin(), nbs.end()), nbs.end());
            totalAdj += nbs.size();
            groupAdjOffset[g + 1] = static_cast<uint32_t>(totalAdj);
        }
        groupAdjData.clear();
        groupAdjData.reserve(totalAdj);
        for (std::size_t g = 0; g < groupCount; ++g) {
            const auto& nbs = tempAdj[g];
            groupAdjData.insert(groupAdjData.end(), nbs.begin(), nbs.end());
        }

        triWeightedNormals.assign(triCount * 3, 0.0f);
        taubinScratchA.resize(groupCount);
        taubinScratchB.resize(groupCount);
    }

    inline Vec3 computeWeightedFaceNormal(std::size_t t) const {
        const std::size_t tb = t * 3;
        const std::size_t o0 = static_cast<std::size_t>(indices[tb]) * 3;
        const std::size_t o1 = static_cast<std::size_t>(indices[tb + 1]) * 3;
        const std::size_t o2 = static_cast<std::size_t>(indices[tb + 2]) * 3;
        const Vec3 v0(vertices[o0], vertices[o0 + 1], vertices[o0 + 2]);
        const Vec3 v1(vertices[o1], vertices[o1 + 1], vertices[o1 + 2]);
        const Vec3 v2(vertices[o2], vertices[o2 + 1], vertices[o2 + 2]);
        return cross(v1 - v0, v2 - v0);
    }

    void refreshAllFaceNormalsCache() {
        for (std::size_t t = 0; t < triCount; ++t) {
            const Vec3 wn = computeWeightedFaceNormal(t);
            const std::size_t tb = t * 3;
            triWeightedNormals[tb] = wn.x;
            triWeightedNormals[tb + 1] = wn.y;
            triWeightedNormals[tb + 2] = wn.z;
        }
    }

    void recomputeAllNormals() {
        if (vertexCount == 0) return;
        std::fill(normals.begin(), normals.end(), 0.0f);
        for (std::size_t t = 0; t < triCount; ++t) {
            const Vec3 wn = computeWeightedFaceNormal(t);
            const std::size_t tb = t * 3;
            triWeightedNormals[tb] = wn.x;
            triWeightedNormals[tb + 1] = wn.y;
            triWeightedNormals[tb + 2] = wn.z;

            for (int c = 0; c < 3; ++c) {
                const std::size_t o = static_cast<std::size_t>(indices[tb + c]) * 3;
                normals[o] += wn.x;
                normals[o + 1] += wn.y;
                normals[o + 2] += wn.z;
            }
        }
        // Accumulate across welded groups so UV seams share seamless normals
        for (std::size_t g = 0; g < groupCount; ++g) {
            const uint32_t begin = weldGroupOffset[g];
            const uint32_t end = weldGroupOffset[g + 1];
            Vec3 sum(0.0f, 0.0f, 0.0f);
            for (uint32_t k = begin; k < end; ++k) {
                const std::size_t o = static_cast<std::size_t>(weldGroupVerts[k]) * 3;
                sum.x += normals[o];
                sum.y += normals[o + 1];
                sum.z += normals[o + 2];
            }
            const Vec3 n = normalizeOrFallback(sum, Vec3(0.0f, 1.0f, 0.0f));
            for (uint32_t k = begin; k < end; ++k) {
                const std::size_t o = static_cast<std::size_t>(weldGroupVerts[k]) * 3;
                normals[o] = n.x;
                normals[o + 1] = n.y;
                normals[o + 2] = n.z;
            }
        }
    }

    // O(dirty_area) incremental normal recomputation for sculpted vertices & their 1-ring
    void recomputeNormalsForDirtyVerts(const std::vector<uint32_t>& movedVerts) {
        if (movedVerts.empty()) return;

        const uint32_t tStamp = nextTriStamp();
        const uint32_t gStamp = nextGroupStamp();
        dirtyTrisScratch.clear();
        dirtyGroupsScratch.clear();

        // Collect all triangles incident to moved vertices
        for (uint32_t v : movedVerts) {
            const uint32_t g = weldGroup[v];
            if (groupStamp[g] != gStamp) {
                groupStamp[g] = gStamp;
                dirtyGroupsScratch.push_back(g);
            }
            const uint32_t begin = vertTriOffset[v];
            const uint32_t end = vertTriOffset[v + 1];
            for (uint32_t i = begin; i < end; ++i) {
                const uint32_t t = vertTriData[i];
                if (triStamp[t] != tStamp) {
                    triStamp[t] = tStamp;
                    dirtyTrisScratch.push_back(t);
                }
            }
        }

        // Update cached weighted face normals & expand dirty group set to 1-ring corners
        for (uint32_t t : dirtyTrisScratch) {
            const Vec3 wn = computeWeightedFaceNormal(t);
            const std::size_t tb = static_cast<std::size_t>(t) * 3;
            triWeightedNormals[tb] = wn.x;
            triWeightedNormals[tb + 1] = wn.y;
            triWeightedNormals[tb + 2] = wn.z;

            for (int c = 0; c < 3; ++c) {
                const uint32_t v = static_cast<uint32_t>(indices[tb + c]);
                const uint32_t g = weldGroup[v];
                if (groupStamp[g] != gStamp) {
                    groupStamp[g] = gStamp;
                    dirtyGroupsScratch.push_back(g);
                }
            }
        }

        // Recompute seamless group-averaged normals for every touched weld group
        for (uint32_t g : dirtyGroupsScratch) {
            const uint32_t gBegin = weldGroupOffset[g];
            const uint32_t gEnd = weldGroupOffset[g + 1];
            Vec3 sum(0.0f, 0.0f, 0.0f);
            for (uint32_t k = gBegin; k < gEnd; ++k) {
                const uint32_t v = weldGroupVerts[k];
                const uint32_t tBegin = vertTriOffset[v];
                const uint32_t tEnd = vertTriOffset[v + 1];
                for (uint32_t ti = tBegin; ti < tEnd; ++ti) {
                    const std::size_t tb = static_cast<std::size_t>(vertTriData[ti]) * 3;
                    sum.x += triWeightedNormals[tb];
                    sum.y += triWeightedNormals[tb + 1];
                    sum.z += triWeightedNormals[tb + 2];
                }
            }
            const Vec3 n = normalizeOrFallback(sum, Vec3(0.0f, 1.0f, 0.0f));
            for (uint32_t k = gBegin; k < gEnd; ++k) {
                const std::size_t o = static_cast<std::size_t>(weldGroupVerts[k]) * 3;
                normals[o] = n.x;
                normals[o + 1] = n.y;
                normals[o + 2] = n.z;
            }
        }
    }

    // -------------------------------------------------------------------------
    // BVH Build, Refit, Raycast, and Sphere Query
    // -------------------------------------------------------------------------

    void updateTriangleBounds(std::size_t t) {
        const std::size_t tb = t * 3;
        const std::size_t o0 = static_cast<std::size_t>(indices[tb]) * 3;
        const std::size_t o1 = static_cast<std::size_t>(indices[tb + 1]) * 3;
        const std::size_t o2 = static_cast<std::size_t>(indices[tb + 2]) * 3;
        AABB b;
        b.expand(Vec3(vertices[o0], vertices[o0 + 1], vertices[o0 + 2]));
        b.expand(Vec3(vertices[o1], vertices[o1 + 1], vertices[o1 + 2]));
        b.expand(Vec3(vertices[o2], vertices[o2 + 1], vertices[o2 + 2]));
        triBounds[t] = b;
    }

    void rebuildBvh() {
        bvhNodes.clear();
        bvhTriOrder.resize(triCount);
        triBounds.resize(triCount);
        std::iota(bvhTriOrder.begin(), bvhTriOrder.end(), 0u);
        for (std::size_t t = 0; t < triCount; ++t) {
            updateTriangleBounds(t);
        }
        bvhDirty = false;
        bvhNeedsRebuild = false;
        if (triCount == 0) return;

        bvhNodes.reserve(triCount * 2);
        bvhNodes.emplace_back();  // root index 0
        buildBvhRecursive(0, 0, static_cast<uint32_t>(triCount));
    }

    void buildBvhRecursive(uint32_t nodeIdx, uint32_t start, uint32_t count) {
        AABB bounds;
        AABB centroidBounds;
        for (uint32_t i = 0; i < count; ++i) {
            const AABB& tb = triBounds[bvhTriOrder[start + i]];
            bounds.expand(tb);
            const Vec3 c = (tb.min + tb.max) * 0.5f;
            centroidBounds.expand(c);
        }
        bvhNodes[nodeIdx].bounds = bounds;

        constexpr uint32_t kLeafSize = 8;
        if (count <= kLeafSize) {
            bvhNodes[nodeIdx].leftOrFirst = start;
            bvhNodes[nodeIdx].triCount = count;
            return;
        }

        const Vec3 ext = centroidBounds.max - centroidBounds.min;
        int axis = 0;
        if (ext.y > ext.x && ext.y >= ext.z) axis = 1;
        else if (ext.z > ext.x && ext.z > ext.y) axis = 2;

        const float axisExtent = (axis == 0) ? ext.x : ((axis == 1) ? ext.y : ext.z);
        if (axisExtent <= 1e-6f) {
            bvhNodes[nodeIdx].leftOrFirst = start;
            bvhNodes[nodeIdx].triCount = count;
            return;
        }

        const uint32_t mid = start + count / 2;
        std::nth_element(
            bvhTriOrder.begin() + start,
            bvhTriOrder.begin() + mid,
            bvhTriOrder.begin() + start + count,
            [&](uint32_t a, uint32_t b) {
                const AABB& ba = triBounds[a];
                const AABB& bb = triBounds[b];
                const float ca = (axis == 0) ? (ba.min.x + ba.max.x)
                                             : ((axis == 1) ? (ba.min.y + ba.max.y) : (ba.min.z + ba.max.z));
                const float cb = (axis == 0) ? (bb.min.x + bb.max.x)
                                             : ((axis == 1) ? (bb.min.y + bb.max.y) : (bb.min.z + bb.max.z));
                return ca < cb;
            }
        );

        const uint32_t leftIdx = static_cast<uint32_t>(bvhNodes.size());
        bvhNodes.emplace_back();
        bvhNodes.emplace_back();
        bvhNodes[nodeIdx].leftOrFirst = leftIdx;
        bvhNodes[nodeIdx].triCount = 0;

        buildBvhRecursive(leftIdx, start, mid - start);
        buildBvhRecursive(leftIdx + 1, mid, start + count - mid);
    }

    void refitBvhIfDirty() {
        if (bvhNeedsRebuild || bvhNodes.empty()) {
            rebuildBvh();
            return;
        }
        if (!bvhDirty) return;

        for (std::size_t t = 0; t < triCount; ++t) {
            updateTriangleBounds(t);
        }
        // Bottom-up refit: children always have higher index than their parent
        for (std::size_t i = bvhNodes.size(); i-- > 0;) {
            BvhNode& node = bvhNodes[i];
            if (node.triCount > 0) {
                AABB b;
                for (uint32_t k = 0; k < node.triCount; ++k) {
                    b.expand(triBounds[bvhTriOrder[node.leftOrFirst + k]]);
                }
                node.bounds = b;
            } else {
                AABB b = bvhNodes[node.leftOrFirst].bounds;
                b.expand(bvhNodes[node.leftOrFirst + 1].bounds);
                node.bounds = b;
            }
        }
        bvhDirty = false;
    }

    bool raycast(
        const Vec3& rayOrigin,
        const Vec3& rawDir,
        float& outT,
        Vec3& outHitPos,
        Vec3& outHitNormal,
        int32_t& outTriIdx
    ) {
        if (triCount == 0) return false;
        const float dirLenSq = lengthSq(rawDir);
        if (!std::isfinite(dirLenSq) || dirLenSq <= 1e-12f) return false;

        refitBvhIfDirty();
        if (bvhNodes.empty()) return false;

        const Vec3 dir = rawDir * (1.0f / std::sqrt(dirLenSq));
        const Vec3 invDir = safeInvDir(dir);

        float closestT = std::numeric_limits<float>::max();
        int32_t bestTri = -1;

        traversalStack.clear();
        traversalStack.push_back(0);

        while (!traversalStack.empty()) {
            const uint32_t nodeIdx = traversalStack.back();
            traversalStack.pop_back();

            const BvhNode& node = bvhNodes[nodeIdx];
            float tMin = 0.0f;
            if (!node.bounds.intersectRay(rayOrigin, invDir, closestT, tMin)) {
                continue;
            }

            if (node.triCount > 0) {
                for (uint32_t k = 0; k < node.triCount; ++k) {
                    const uint32_t t = bvhTriOrder[node.leftOrFirst + k];
                    const std::size_t tb = static_cast<std::size_t>(t) * 3;
                    const std::size_t o0 = static_cast<std::size_t>(indices[tb]) * 3;
                    const std::size_t o1 = static_cast<std::size_t>(indices[tb + 1]) * 3;
                    const std::size_t o2 = static_cast<std::size_t>(indices[tb + 2]) * 3;

                    const Vec3 v0(vertices[o0], vertices[o0 + 1], vertices[o0 + 2]);
                    const Vec3 v1(vertices[o1], vertices[o1 + 1], vertices[o1 + 2]);
                    const Vec3 v2(vertices[o2], vertices[o2 + 1], vertices[o2 + 2]);

                    float hitT = 0.0f;
                    if (intersectRayTriangle(rayOrigin, dir, v0, v1, v2, hitT)) {
                        if (hitT >= 0.0f && hitT < closestT) {
                            closestT = hitT;
                            bestTri = static_cast<int32_t>(t);
                        }
                    }
                }
            } else {
                const uint32_t l = node.leftOrFirst;
                const uint32_t r = l + 1;
                float tl = 0.0f, tr = 0.0f;
                const bool hitL = bvhNodes[l].bounds.intersectRay(rayOrigin, invDir, closestT, tl);
                const bool hitR = bvhNodes[r].bounds.intersectRay(rayOrigin, invDir, closestT, tr);
                if (hitL && hitR) {
                    // Push farther child first so nearer child is popped first
                    if (tl < tr) {
                        traversalStack.push_back(r);
                        traversalStack.push_back(l);
                    } else {
                        traversalStack.push_back(l);
                        traversalStack.push_back(r);
                    }
                } else if (hitL) {
                    traversalStack.push_back(l);
                } else if (hitR) {
                    traversalStack.push_back(r);
                }
            }
        }

        if (bestTri < 0) return false;
        outT = closestT;
        outHitPos = rayOrigin + dir * closestT;
        outTriIdx = bestTri;

        const std::size_t tb = static_cast<std::size_t>(bestTri) * 3;
        const Vec3 faceN(triWeightedNormals[tb], triWeightedNormals[tb + 1], triWeightedNormals[tb + 2]);
        Vec3 n = normalizeOrFallback(faceN, Vec3(0.0f, 1.0f, 0.0f));
        if (dot(n, dir) > 0.0f) {
            n = -n;
        }
        outHitNormal = n;
        return true;
    }

    // Collects unique vertices inside sphere using BVH overlap query (O(local area))
    void queryAffectedVertices(
        const Vec3& center,
        float radius,
        int falloffType,
        const Vec3& refNormal,
        bool frontFacesOnly,
        const std::vector<float>& sourceVerts,
        const std::vector<float>& sourceNorms,
        std::vector<uint32_t>& outVerts,
        std::vector<float>& outWeights
    ) {
        outVerts.clear();
        outWeights.clear();
        if (triCount == 0 || radius <= kEpsilon) return;

        refitBvhIfDirty();
        const float radiusSq = radius * radius;
        const uint32_t vStamp = nextVertStamp();

        traversalStack.clear();
        traversalStack.push_back(0);

        while (!traversalStack.empty()) {
            const uint32_t nodeIdx = traversalStack.back();
            traversalStack.pop_back();
            const BvhNode& node = bvhNodes[nodeIdx];
            if (!node.bounds.overlapsSphere(center, radiusSq)) {
                continue;
            }
            if (node.triCount > 0) {
                for (uint32_t k = 0; k < node.triCount; ++k) {
                    const uint32_t t = bvhTriOrder[node.leftOrFirst + k];
                    const std::size_t tb = static_cast<std::size_t>(t) * 3;
                    for (int c = 0; c < 3; ++c) {
                        const uint32_t v = static_cast<uint32_t>(indices[tb + c]);
                        if (vertStamp[v] == vStamp) continue;
                        vertStamp[v] = vStamp;

                        const std::size_t o = static_cast<std::size_t>(v) * 3;
                        const Vec3 p(sourceVerts[o], sourceVerts[o + 1], sourceVerts[o + 2]);
                        const float dSq = lengthSq(p - center);
                        if (dSq >= radiusSq) continue;

                        if (frontFacesOnly) {
                            const Vec3 vn(sourceNorms[o], sourceNorms[o + 1], sourceNorms[o + 2]);
                            if (dot(vn, refNormal) < -0.15f) continue;
                        }

                        const float w = evalFalloff(std::sqrt(dSq), radius, falloffType);
                        if (w <= 0.0f) continue;
                        outVerts.push_back(v);
                        outWeights.push_back(w);
                    }
                }
            } else {
                traversalStack.push_back(node.leftOrFirst);
                traversalStack.push_back(node.leftOrFirst + 1);
            }
        }
    }

    void buildDabTargets(
        const Vec3& hit,
        const Vec3& strokeDir,
        int symmetryFlags,
        int radialCount,
        std::vector<DabTarget>& outTargets
    ) const {
        outTargets.clear();
        const int rCount = std::max(1, std::min(8, radialCount));
        const bool symX = (symmetryFlags & kSymX) != 0;
        const bool symY = (symmetryFlags & kSymY) != 0;
        const bool symZ = (symmetryFlags & kSymZ) != 0;
        const int xs = symX ? 2 : 1;
        const int ys = symY ? 2 : 1;
        const int zs = symZ ? 2 : 1;
        const float xSigns[2] = {1.0f, -1.0f};
        const float ySigns[2] = {1.0f, -1.0f};
        const float zSigns[2] = {1.0f, -1.0f};

        outTargets.reserve(static_cast<std::size_t>(xs * ys * zs * rCount));
        for (int ri = 0; ri < rCount; ++ri) {
            const float angle = (kTwoPi * static_cast<float>(ri)) / static_cast<float>(rCount);
            const float cosA = std::cos(angle);
            const float sinA = std::sin(angle);
            const Vec3 rHit = (ri == 0) ? hit : rotateAroundY(hit, cosA, sinA);
            const Vec3 rDir = (ri == 0) ? strokeDir : rotateAroundY(strokeDir, cosA, sinA);

            for (int ix = 0; ix < xs; ++ix) {
                for (int iy = 0; iy < ys; ++iy) {
                    for (int iz = 0; iz < zs; ++iz) {
                        const float sx = xSigns[ix];
                        const float sy = ySigns[iy];
                        const float sz = zSigns[iz];
                        outTargets.push_back({
                            {rHit.x * sx, rHit.y * sy, rHit.z * sz},
                            {rDir.x * sx, rDir.y * sy, rDir.z * sz},
                            sx, sy, sz, cosA, sinA
                        });
                    }
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Stroke Lifecycle & All 14 Brushes
    // -------------------------------------------------------------------------

    void beginStroke(
        const Vec3& hit,
        const Vec3& hitNormal,
        int brushType,
        float radius,
        int falloffType,
        int symmetryFlags,
        int radialCount,
        bool frontFacesOnly
    ) {
        strokeStartVertices = vertices;
        strokeStartNormals = normals;
        strokeGrabSets.clear();
        buildDabTargets(hit, Vec3(0.0f, 0.0f, 0.0f), symmetryFlags, radialCount, strokeDabOrigins);
        strokeActive = true;

        if (brushType == kBrushGrab) {
            const Vec3 nNorm = normalizeOrFallback(hitNormal, Vec3(0.0f, 1.0f, 0.0f));
            strokeGrabSets.resize(strokeDabOrigins.size());
            for (std::size_t ti = 0; ti < strokeDabOrigins.size(); ++ti) {
                const DabTarget& dt = strokeDabOrigins[ti];
                const Vec3 symN = rotateAroundY(
                    Vec3(nNorm.x * dt.signX, nNorm.y * dt.signY, nNorm.z * dt.signZ),
                    dt.cosY,
                    dt.sinY
                );
                queryAffectedVertices(
                    dt.hit,
                    radius,
                    falloffType,
                    symN,
                    frontFacesOnly,
                    strokeStartVertices,
                    strokeStartNormals,
                    affectedVertsScratch,
                    affectedWeightsScratch
                );
                auto& set = strokeGrabSets[ti];
                set.reserve(affectedVertsScratch.size());
                for (std::size_t i = 0; i < affectedVertsScratch.size(); ++i) {
                    const uint32_t v = affectedVertsScratch[i];
                    const float unmasked = 1.0f - clampf(mask[v], 0.0f, 1.0f);
                    const float w = affectedWeightsScratch[i] * unmasked;
                    if (w <= 0.0f) continue;
                    const std::size_t o = static_cast<std::size_t>(v) * 3;
                    set.push_back({v, w, Vec3(strokeStartVertices[o], strokeStartVertices[o + 1], strokeStartVertices[o + 2])});
                }
            }
        }
    }

    int32_t applyDab(
        const Vec3& hit,
        const Vec3& strokeDir,
        const Vec3& hitNormalHint,
        int brushType,
        float radius,
        float strength,
        int falloffType,
        bool invert,
        int symmetryFlags,
        int radialCount,
        bool frontFacesOnly,
        float autoSmoothStrength
    ) {
        if (vertexCount == 0 || radius <= kEpsilon || std::fabs(strength) <= 1e-7f) {
            return 0;
        }
        if (!strokeActive) {
            beginStroke(hit, hitNormalHint, brushType, radius, falloffType, symmetryFlags, radialCount, frontFacesOnly);
        }

        const float signedStrength = invert ? -strength : strength;
        buildDabTargets(hit, strokeDir, symmetryFlags, radialCount, targetsScratch);

        dirtyVertsScratch.clear();
        const Vec3 normHint = normalizeOrFallback(hitNormalHint, Vec3(0.0f, 1.0f, 0.0f));

        for (std::size_t ti = 0; ti < targetsScratch.size(); ++ti) {
            const DabTarget& dt = targetsScratch[ti];

            // Grab uses stroke-start vertices & locked vertex set for rock-solid, zero-drift dragging
            if (brushType == kBrushGrab && ti < strokeGrabSets.size()) {
                const auto& grabSet = strokeGrabSets[ti];
                if (grabSet.empty()) continue;
                const DabTarget& startTarget = strokeDabOrigins[ti];
                const Vec3 totalDrag = dt.hit - startTarget.hit;
                const float gain = clampf(std::fabs(strength) * 1.35f, 0.1f, 2.5f);
                for (const GrabVertexState& gs : grabSet) {
                    const std::size_t o = static_cast<std::size_t>(gs.vertIdx) * 3;
                    const Vec3 next = gs.offset + totalDrag * (gs.weight * gain);
                    if (isFiniteVec3(next)) {
                        vertices[o] = next.x;
                        vertices[o + 1] = next.y;
                        vertices[o + 2] = next.z;
                        dirtyVertsScratch.push_back(gs.vertIdx);
                    }
                }
                continue;
            }

            const Vec3 symHintN = rotateAroundY(
                Vec3(normHint.x * dt.signX, normHint.y * dt.signY, normHint.z * dt.signZ),
                dt.cosY,
                dt.sinY
            );

            queryAffectedVertices(
                dt.hit,
                radius,
                falloffType,
                symHintN,
                frontFacesOnly,
                vertices,
                normals,
                affectedVertsScratch,
                affectedWeightsScratch
            );

            const std::size_t nAff = affectedVertsScratch.size();
            if (nAff == 0) continue;

            // Compute weighted area center and average normal once per mirror target
            Vec3 weightedPos(0.0f, 0.0f, 0.0f);
            Vec3 weightedNorm(0.0f, 0.0f, 0.0f);
            float totalW = 0.0f;
            for (std::size_t i = 0; i < nAff; ++i) {
                const uint32_t v = affectedVertsScratch[i];
                const float w = affectedWeightsScratch[i];
                const std::size_t o = static_cast<std::size_t>(v) * 3;
                weightedPos += Vec3(vertices[o], vertices[o + 1], vertices[o + 2]) * w;
                weightedNorm += Vec3(normals[o], normals[o + 1], normals[o + 2]) * w;
                totalW += w;
            }
            if (totalW <= kEpsilon) continue;

            const Vec3 planeCenter = weightedPos / totalW;
            const Vec3 avgNormal = normalizeOrFallback(weightedNorm, symHintN);
            const Vec3 moveDir = normalizeOrFallback(dt.strokeDir, Vec3(0.0f, 0.0f, 0.0f));
            const bool hasMoveDir = lengthSq(dt.strokeDir) > 1e-8f;
            const float dragLen = length(dt.strokeDir);

            // Build orthonormal tangent frame for Clay Strips
            Vec3 stripTan = moveDir - avgNormal * dot(moveDir, avgNormal);
            if (lengthSq(stripTan) < 1e-8f) {
                const Vec3 ref = (std::fabs(avgNormal.y) < 0.9f) ? Vec3(0.0f, 1.0f, 0.0f) : Vec3(1.0f, 0.0f, 0.0f);
                stripTan = cross(avgNormal, ref);
            }
            stripTan = normalizeOrFallback(stripTan, Vec3(1.0f, 0.0f, 0.0f));
            const Vec3 stripBit = normalizeOrFallback(cross(avgNormal, stripTan), Vec3(0.0f, 0.0f, 1.0f));

            if (brushType == kBrushMask) {
                for (std::size_t i = 0; i < nAff; ++i) {
                    const uint32_t v = affectedVertsScratch[i];
                    const float delta = signedStrength * affectedWeightsScratch[i] * 0.65f;
                    mask[v] = clampf(mask[v] + delta, 0.0f, 1.0f);
                }
                revision++;
                continue;
            }

            if (brushType == kBrushSmooth) {
                smoothTargetScratch.resize(nAff);
                for (std::size_t i = 0; i < nAff; ++i) {
                    const uint32_t v = affectedVertsScratch[i];
                    const uint32_t g = weldGroup[v];
                    const uint32_t adjBegin = groupAdjOffset[g];
                    const uint32_t adjEnd = groupAdjOffset[g + 1];
                    Vec3 avg(0.0f, 0.0f, 0.0f);
                    uint32_t nbCount = 0;
                    for (uint32_t ai = adjBegin; ai < adjEnd; ++ai) {
                        const uint32_t ng = groupAdjData[ai];
                        const uint32_t nv = weldGroupVerts[weldGroupOffset[ng]];
                        const std::size_t no = static_cast<std::size_t>(nv) * 3;
                        avg += Vec3(vertices[no], vertices[no + 1], vertices[no + 2]);
                        nbCount++;
                    }
                    const std::size_t o = static_cast<std::size_t>(v) * 3;
                    const Vec3 cur(vertices[o], vertices[o + 1], vertices[o + 2]);
                    smoothTargetScratch[i] = (nbCount > 0) ? (avg / static_cast<float>(nbCount)) : cur;
                }
                for (std::size_t i = 0; i < nAff; ++i) {
                    const uint32_t v = affectedVertsScratch[i];
                    const float unmasked = 1.0f - clampf(mask[v], 0.0f, 1.0f);
                    const float blend = clampf(std::fabs(strength) * affectedWeightsScratch[i] * unmasked, 0.0f, 1.0f);
                    if (blend <= 0.0f) continue;
                    const std::size_t o = static_cast<std::size_t>(v) * 3;
                    const Vec3 cur(vertices[o], vertices[o + 1], vertices[o + 2]);
                    const Vec3 next = cur + (smoothTargetScratch[i] - cur) * blend;
                    vertices[o] = next.x;
                    vertices[o + 1] = next.y;
                    vertices[o + 2] = next.z;
                    dirtyVertsScratch.push_back(v);
                }
                continue;
            }

            for (std::size_t i = 0; i < nAff; ++i) {
                const uint32_t v = affectedVertsScratch[i];
                const float unmasked = 1.0f - clampf(mask[v], 0.0f, 1.0f);
                const float w = affectedWeightsScratch[i] * unmasked;
                if (w <= 0.0f) continue;

                const std::size_t o = static_cast<std::size_t>(v) * 3;
                const Vec3 pos(vertices[o], vertices[o + 1], vertices[o + 2]);
                const Vec3 vNorm = normalizeOrFallback(Vec3(normals[o], normals[o + 1], normals[o + 2]), avgNormal);
                Vec3 next = pos;

                switch (brushType) {
                    case kBrushDraw: {
                        const float d = signedStrength * w * 0.25f;
                        next = pos + avgNormal * d;
                        break;
                    }
                    case kBrushClay: {
                        const float signedDist = dot(pos - planeCenter, avgNormal);
                        const float targetHeight = signedStrength * 0.28f;
                        const float delta = (targetHeight - signedDist) * w * 0.48f;
                        next = pos + avgNormal * delta;
                        break;
                    }
                    case kBrushClayStrips: {
                        // Sharp rectangular clay strip aligned to drag direction
                        const Vec3 rel = pos - dt.hit;
                        const float along = std::fabs(dot(rel, stripTan)) / radius;
                        const float across = std::fabs(dot(rel, stripBit)) / radius;
                        const float boxMetric = std::max(along, across * 1.15f);
                        const float stripMask = clampf(1.0f - boxMetric * boxMetric, 0.0f, 1.0f) * unmasked;
                        if (stripMask <= 0.0f) break;
                        const float signedDist = dot(pos - planeCenter, avgNormal);
                        const float targetHeight = signedStrength * 0.32f;
                        const float delta = (targetHeight - signedDist) * stripMask * 0.62f;
                        next = pos + avgNormal * delta;
                        break;
                    }
                    case kBrushInflate: {
                        const float d = signedStrength * w * 0.25f;
                        next = pos + vNorm * d;
                        break;
                    }
                    case kBrushPinch: {
                        const Vec3 toCenter = dt.hit - pos;
                        const float pull = clampf(signedStrength * w * 0.38f, -0.6f, 0.6f);
                        next = pos + toCenter * pull;
                        break;
                    }
                    case kBrushCrease: {
                        const Vec3 toCenter = dt.hit - pos;
                        const Vec3 tangentPinch = toCenter - vNorm * dot(toCenter, vNorm);
                        const float pinch = clampf(std::fabs(strength) * w * 0.32f, 0.0f, 0.48f);
                        const float carve = signedStrength * w * w * 0.34f;
                        next = pos + tangentPinch * pinch - vNorm * carve;
                        break;
                    }
                    case kBrushFlatten: {
                        const float signedDist = dot(pos - planeCenter, avgNormal);
                        const float blend = clampf(std::fabs(strength) * w, 0.0f, 1.0f);
                        next = pos - avgNormal * (signedDist * blend);
                        break;
                    }
                    case kBrushScrape: {
                        // Planing brush: only shaves vertices protruding above (or below if inverted) the local plane
                        const float signedDist = dot(pos - planeCenter, avgNormal);
                        const float blend = clampf(std::fabs(strength) * w, 0.0f, 1.0f);
                        if ((!invert && signedDist > 0.0f) || (invert && signedDist < 0.0f)) {
                            next = pos - avgNormal * (signedDist * blend);
                        }
                        break;
                    }
                    case kBrushLayer: {
                        // Constant-height sculpting measured from strokeStartVertices
                        const Vec3 basePos(strokeStartVertices[o], strokeStartVertices[o + 1], strokeStartVertices[o + 2]);
                        const Vec3 baseNorm = normalizeOrFallback(
                            Vec3(strokeStartNormals[o], strokeStartNormals[o + 1], strokeStartNormals[o + 2]),
                            avgNormal
                        );
                        const float maxHeight = signedStrength * radius * 0.42f;
                        const float curDisp = dot(pos - basePos, baseNorm);
                        const float desired = maxHeight * w;
                        const float step = (desired - curDisp) * 0.55f;
                        next = pos + baseNorm * step;
                        break;
                    }
                    case kBrushTwist: {
                        // Rotates vertices around brush surface normal axis
                        const Vec3 rel = pos - dt.hit;
                        const float axial = dot(rel, avgNormal);
                        const Vec3 planar = rel - avgNormal * axial;
                        const float angle = signedStrength * w * 0.65f;
                        const float c = std::cos(angle);
                        const float s = std::sin(angle);
                        const Vec3 rotPlanar = planar * c + cross(avgNormal, planar) * s;
                        next = dt.hit + avgNormal * axial + rotPlanar;
                        break;
                    }
                    case kBrushSnakeHook: {
                        if (hasMoveDir) {
                            const float pull = clampf(dragLen * std::fabs(strength) * 1.45f, 0.0f, radius * 0.85f) * w;
                            next = pos + moveDir * pull + avgNormal * (signedStrength * w * 0.04f);
                        } else {
                            next = pos + avgNormal * (signedStrength * w * 0.18f);
                        }
                        break;
                    }
                    default:
                        break;
                }

                if (isFiniteVec3(next) && (next.x != pos.x || next.y != pos.y || next.z != pos.z)) {
                    vertices[o] = next.x;
                    vertices[o + 1] = next.y;
                    vertices[o + 2] = next.z;
                    dirtyVertsScratch.push_back(v);
                }
            }

            // Optional post-dab auto-smooth (keeps sculpted clay crisp without stepping)
            if (autoSmoothStrength > 0.001f && brushType != kBrushSmooth) {
                const float sAmt = clampf(autoSmoothStrength, 0.0f, 0.45f);
                smoothTargetScratch.resize(nAff);
                for (std::size_t i = 0; i < nAff; ++i) {
                    const uint32_t v = affectedVertsScratch[i];
                    const uint32_t g = weldGroup[v];
                    const uint32_t adjBegin = groupAdjOffset[g];
                    const uint32_t adjEnd = groupAdjOffset[g + 1];
                    Vec3 avg(0.0f, 0.0f, 0.0f);
                    uint32_t nbCount = 0;
                    for (uint32_t ai = adjBegin; ai < adjEnd; ++ai) {
                        const uint32_t nv = weldGroupVerts[weldGroupOffset[groupAdjData[ai]]];
                        const std::size_t no = static_cast<std::size_t>(nv) * 3;
                        avg += Vec3(vertices[no], vertices[no + 1], vertices[no + 2]);
                        nbCount++;
                    }
                    const std::size_t o = static_cast<std::size_t>(v) * 3;
                    smoothTargetScratch[i] = (nbCount > 0)
                        ? (avg / static_cast<float>(nbCount))
                        : Vec3(vertices[o], vertices[o + 1], vertices[o + 2]);
                }
                for (std::size_t i = 0; i < nAff; ++i) {
                    const uint32_t v = affectedVertsScratch[i];
                    const float unmasked = 1.0f - clampf(mask[v], 0.0f, 1.0f);
                    const float blend = sAmt * affectedWeightsScratch[i] * unmasked;
                    if (blend <= 0.0f) continue;
                    const std::size_t o = static_cast<std::size_t>(v) * 3;
                    const Vec3 cur(vertices[o], vertices[o + 1], vertices[o + 2]);
                    const Vec3 next = cur + (smoothTargetScratch[i] - cur) * blend;
                    if (isFiniteVec3(next)) {
                        vertices[o] = next.x;
                        vertices[o + 1] = next.y;
                        vertices[o + 2] = next.z;
                        dirtyVertsScratch.push_back(v);
                    }
                }
            }
        }

        if (!dirtyVertsScratch.empty()) {
            // Deduplicate dirty vertices & weld seams synchronously if needed
            std::sort(dirtyVertsScratch.begin(), dirtyVertsScratch.end());
            dirtyVertsScratch.erase(
                std::unique(dirtyVertsScratch.begin(), dirtyVertsScratch.end()),
                dirtyVertsScratch.end()
            );
            recomputeNormalsForDirtyVerts(dirtyVertsScratch);
            bvhDirty = true;
            revision++;
        }
        return static_cast<int32_t>(dirtyVertsScratch.size());
    }

    void endStroke() {
        strokeActive = false;
        strokeGrabSets.clear();
        if (bvhDirty) {
            refitBvhIfDirty();
        }
    }

    // Volume-preserving global Taubin smooth (lambda > 0, mu < -lambda)
    void applyTaubinSmooth(float lambda = 0.5f, float mu = -0.53f, int iterations = 2) {
        if (groupCount == 0 || iterations <= 0) return;
        const int iters = std::min(iterations, 20);
        taubinScratchA.resize(groupCount);
        taubinScratchB.resize(groupCount);

        auto loadGroups = [&]() {
            for (std::size_t g = 0; g < groupCount; ++g) {
                const uint32_t v = weldGroupVerts[weldGroupOffset[g]];
                const std::size_t o = static_cast<std::size_t>(v) * 3;
                taubinScratchA[g] = Vec3(vertices[o], vertices[o + 1], vertices[o + 2]);
            }
        };

        auto step = [&](float factor) {
            for (std::size_t g = 0; g < groupCount; ++g) {
                const uint32_t adjBegin = groupAdjOffset[g];
                const uint32_t adjEnd = groupAdjOffset[g + 1];
                const uint32_t count = adjEnd - adjBegin;
                if (count == 0) {
                    taubinScratchB[g] = taubinScratchA[g];
                    continue;
                }
                Vec3 avg(0.0f, 0.0f, 0.0f);
                for (uint32_t ai = adjBegin; ai < adjEnd; ++ai) {
                    avg += taubinScratchA[groupAdjData[ai]];
                }
                avg = avg / static_cast<float>(count);
                const float unmasked = 1.0f - clampf(mask[weldGroupVerts[weldGroupOffset[g]]], 0.0f, 1.0f);
                taubinScratchB[g] = taubinScratchA[g] + (avg - taubinScratchA[g]) * (factor * unmasked);
            }
            taubinScratchA.swap(taubinScratchB);
        };

        loadGroups();
        for (int it = 0; it < iters; ++it) {
            step(lambda);
            step(mu);
        }

        for (std::size_t g = 0; g < groupCount; ++g) {
            const Vec3 p = taubinScratchA[g];
            if (!isFiniteVec3(p)) continue;
            const uint32_t begin = weldGroupOffset[g];
            const uint32_t end = weldGroupOffset[g + 1];
            for (uint32_t k = begin; k < end; ++k) {
                const std::size_t o = static_cast<std::size_t>(weldGroupVerts[k]) * 3;
                vertices[o] = p.x;
                vertices[o + 1] = p.y;
                vertices[o + 2] = p.z;
            }
        }
        recomputeAllNormals();
        bvhDirty = true;
        revision++;
    }

    void clearMask() {
        std::fill(mask.begin(), mask.end(), 0.0f);
        revision++;
    }

    void invertMask() {
        for (float& m : mask) {
            m = 1.0f - clampf(m, 0.0f, 1.0f);
        }
        revision++;
    }

    void smoothMask(int iterations = 2) {
        if (groupCount == 0 || iterations <= 0) return;
        std::vector<float> bufA(groupCount, 0.0f);
        std::vector<float> bufB(groupCount, 0.0f);
        for (std::size_t g = 0; g < groupCount; ++g) {
            bufA[g] = mask[weldGroupVerts[weldGroupOffset[g]]];
        }
        for (int it = 0; it < std::min(iterations, 10); ++it) {
            for (std::size_t g = 0; g < groupCount; ++g) {
                const uint32_t adjBegin = groupAdjOffset[g];
                const uint32_t adjEnd = groupAdjOffset[g + 1];
                const uint32_t count = adjEnd - adjBegin;
                if (count == 0) {
                    bufB[g] = bufA[g];
                    continue;
                }
                float sum = 0.0f;
                for (uint32_t ai = adjBegin; ai < adjEnd; ++ai) {
                    sum += bufA[groupAdjData[ai]];
                }
                bufB[g] = bufA[g] * 0.5f + (sum / static_cast<float>(count)) * 0.5f;
            }
            bufA.swap(bufB);
        }
        for (std::size_t g = 0; g < groupCount; ++g) {
            const float m = clampf(bufA[g], 0.0f, 1.0f);
            for (uint32_t k = weldGroupOffset[g]; k < weldGroupOffset[g + 1]; ++k) {
                mask[weldGroupVerts[k]] = m;
            }
        }
        revision++;
    }

private:
    uint32_t nextVertStamp() {
        currentVertStamp++;
        if (currentVertStamp == 0) {
            std::fill(vertStamp.begin(), vertStamp.end(), 0u);
            currentVertStamp = 1;
        }
        return currentVertStamp;
    }

    uint32_t nextTriStamp() {
        currentTriStamp++;
        if (currentTriStamp == 0) {
            std::fill(triStamp.begin(), triStamp.end(), 0u);
            currentTriStamp = 1;
        }
        return currentTriStamp;
    }

    uint32_t nextGroupStamp() {
        currentGroupStamp++;
        if (currentGroupStamp == 0) {
            std::fill(groupStamp.begin(), groupStamp.end(), 0u);
            currentGroupStamp = 1;
        }
        return currentGroupStamp;
    }
};

// O(N) spatial-hash fallback smooth brush for the stateless JNI entry point
inline void applyStatelessSmoothHashGrid(
    const float* verts,
    const std::vector<std::size_t>& affectedIndices,
    const std::vector<float>& affectedWeights,
    const Vec3& planeCenter,
    float radius,
    float strength,
    std::vector<float>& result
) {
    const float neighborRadius = radius * 0.65f;
    const float neighborRadiusSq = neighborRadius * neighborRadius;
    const float invCell = 1.0f / std::max(neighborRadius, kEpsilon);

    std::unordered_map<CellKey, std::vector<std::size_t>, CellKeyHash> grid;
    grid.reserve(affectedIndices.size());
    for (std::size_t i = 0; i < affectedIndices.size(); ++i) {
        const std::size_t o = affectedIndices[i] * 3;
        const CellKey ck{
            static_cast<int32_t>(std::floor(verts[o] * invCell)),
            static_cast<int32_t>(std::floor(verts[o + 1] * invCell)),
            static_cast<int32_t>(std::floor(verts[o + 2] * invCell))
        };
        grid[ck].push_back(affectedIndices[i]);
    }

    for (std::size_t i = 0; i < affectedIndices.size(); ++i) {
        const std::size_t vi = affectedIndices[i];
        const std::size_t oi = vi * 3;
        const Vec3 pi(verts[oi], verts[oi + 1], verts[oi + 2]);
        const int32_t cx = static_cast<int32_t>(std::floor(pi.x * invCell));
        const int32_t cy = static_cast<int32_t>(std::floor(pi.y * invCell));
        const int32_t cz = static_cast<int32_t>(std::floor(pi.z * invCell));

        Vec3 avgPos(0.0f, 0.0f, 0.0f);
        float nWeightSum = 0.0f;

        for (int32_t ox = -1; ox <= 1; ++ox) {
            for (int32_t oy = -1; oy <= 1; ++oy) {
                for (int32_t oz = -1; oz <= 1; ++oz) {
                    auto it = grid.find({cx + ox, cy + oy, cz + oz});
                    if (it == grid.end()) continue;
                    for (std::size_t vj : it->second) {
                        if (vj == vi) continue;
                        const std::size_t oj = vj * 3;
                        const Vec3 pj(verts[oj], verts[oj + 1], verts[oj + 2]);
                        const float dSq = lengthSq(pj - pi);
                        if (dSq < neighborRadiusSq) {
                            const float nw = evalFalloff(std::sqrt(dSq), neighborRadius, kFalloffSmooth);
                            avgPos += pj * nw;
                            nWeightSum += nw;
                        }
                    }
                }
            }
        }

        const Vec3 target = (nWeightSum > kEpsilon) ? (avgPos / nWeightSum) : planeCenter;
        const float blend = clampf(std::fabs(strength) * affectedWeights[i], 0.0f, 1.0f);
        const Vec3 smoothed = pi + (target - pi) * blend;
        result[oi] = smoothed.x;
        result[oi + 1] = smoothed.y;
        result[oi + 2] = smoothed.z;
    }
}

inline bool runSelfTestInternal() {
    const Vec3 v0(-1.0f, -1.0f, 0.0f);
    const Vec3 v1(1.0f, -1.0f, 0.0f);
    const Vec3 v2(0.0f, 1.0f, 0.0f);

    float hitT = -1.0f;
    if (!intersectRayTriangle({0.0f, 0.0f, 5.0f}, {0.0f, 0.0f, -1.0f}, v0, v1, v2, hitT) ||
        std::fabs(hitT - 5.0f) > 1e-4f) {
        return false;
    }
    if (intersectRayTriangle({2.5f, 2.5f, 5.0f}, {0.0f, 0.0f, -1.0f}, v0, v1, v2, hitT)) {
        return false;
    }
    if (intersectRayTriangle({0.0f, 0.0f, 5.0f}, {0.0f, 0.0f, 1.0f}, v0, v1, v2, hitT)) {
        return false;
    }
    if (!intersectRayTriangle({0.25f, -0.25f, 3.0f}, {0.0f, 0.0f, -1.0f}, v0, v1, v2, hitT) ||
        std::fabs(hitT - 3.0f) > 1e-4f) {
        return false;
    }

    // Smoke-test BVH + SculptSession + incremental normals
    const float quadVerts[] = {
        -1.0f, 0.0f, -1.0f,
         1.0f, 0.0f, -1.0f,
         1.0f, 0.0f,  1.0f,
        -1.0f, 0.0f,  1.0f
    };
    const int32_t quadIdx[] = {0, 2, 1, 0, 3, 2};
    SculptSession session;
    session.init(quadVerts, 12, quadIdx, 6);

    float t = -1.0f;
    Vec3 hp, hn;
    int32_t tri = -1;
    if (!session.raycast({0.0f, 3.0f, 0.0f}, {0.0f, -1.0f, 0.0f}, t, hp, hn, tri)) {
        return false;
    }
    if (std::fabs(t - 3.0f) > 1e-4f) return false;

    const int32_t moved = session.applyDab(
        hp, {0.0f, 0.0f, 0.0f}, hn, kBrushDraw, 1.5f, 0.4f, kFalloffSmooth, false, 0, 1, false, 0.0f
    );
    session.endStroke();
    return moved > 0 && std::isfinite(session.vertices[1]);
}

}  // namespace romodel

#ifndef ROMODEL_NO_JNI
extern "C" {

JNIEXPORT jstring JNICALL
Java_com_logosforgestudios_romodel_nativebridge_NativeMeshEngine_nativeGetEngineInfo(
    JNIEnv* env,
    jobject /* thiz */
) {
    std::string info = "RoModel NativeMeshEngine C++17 (BVH + 14-Brush Sculpt) | ABI=";
    info += romodel::detectAbiName();
    info += " | STD=";
    info += std::to_string(__cplusplus);
#if defined(__clang__)
    info += " | Compiler=Clang " + std::to_string(__clang_major__) + "." +
            std::to_string(__clang_minor__) + "." + std::to_string(__clang_patchlevel__);
#elif defined(__GNUC__)
    info += " | Compiler=GCC " + std::to_string(__GNUC__) + "." +
            std::to_string(__GNUC_MINOR__) + "." + std::to_string(__GNUC_PATCHLEVEL__);
#else
    info += " | Compiler=Unknown";
#endif
    ROMODEL_LOGI("%s", info.c_str());
    return env->NewStringUTF(info.c_str());
}

JNIEXPORT jboolean JNICALL
Java_com_logosforgestudios_romodel_nativebridge_NativeMeshEngine_nativeSelfTest(
    JNIEnv* /* env */,
    jobject /* thiz */
) {
    return romodel::runSelfTestInternal() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jfloatArray JNICALL
Java_com_logosforgestudios_romodel_nativebridge_NativeMeshEngine_nativeRecomputeNormals(
    JNIEnv* env,
    jobject /* thiz */,
    jfloatArray verticesArr,
    jintArray indicesArr
) {
    if (verticesArr == nullptr || indicesArr == nullptr) {
        return env->NewFloatArray(0);
    }
    const jsize vertLen = env->GetArrayLength(verticesArr);
    const jsize idxLen = env->GetArrayLength(indicesArr);
    if (vertLen < 3 || (vertLen % 3) != 0) {
        return env->NewFloatArray(0);
    }

    jfloat* verts = env->GetFloatArrayElements(verticesArr, nullptr);
    jint* indices = env->GetIntArrayElements(indicesArr, nullptr);
    if (verts == nullptr || indices == nullptr) {
        if (verts != nullptr) env->ReleaseFloatArrayElements(verticesArr, verts, JNI_ABORT);
        if (indices != nullptr) env->ReleaseIntArrayElements(indicesArr, indices, JNI_ABORT);
        return env->NewFloatArray(0);
    }

    const std::size_t vertexCount = static_cast<std::size_t>(vertLen / 3);
    std::vector<float> normals(static_cast<std::size_t>(vertLen), 0.0f);

    for (jsize i = 0; i + 2 < idxLen; i += 3) {
        const jint i0 = indices[i];
        const jint i1 = indices[i + 1];
        const jint i2 = indices[i + 2];
        if (i0 < 0 || i1 < 0 || i2 < 0 ||
            static_cast<std::size_t>(i0) >= vertexCount ||
            static_cast<std::size_t>(i1) >= vertexCount ||
            static_cast<std::size_t>(i2) >= vertexCount) {
            continue;
        }
        const std::size_t o0 = static_cast<std::size_t>(i0) * 3;
        const std::size_t o1 = static_cast<std::size_t>(i1) * 3;
        const std::size_t o2 = static_cast<std::size_t>(i2) * 3;

        const romodel::Vec3 v0(verts[o0], verts[o0 + 1], verts[o0 + 2]);
        const romodel::Vec3 v1(verts[o1], verts[o1 + 1], verts[o1 + 2]);
        const romodel::Vec3 v2(verts[o2], verts[o2 + 1], verts[o2 + 2]);
        const romodel::Vec3 wn = romodel::cross(v1 - v0, v2 - v0);

        normals[o0] += wn.x; normals[o0 + 1] += wn.y; normals[o0 + 2] += wn.z;
        normals[o1] += wn.x; normals[o1 + 1] += wn.y; normals[o1 + 2] += wn.z;
        normals[o2] += wn.x; normals[o2 + 1] += wn.y; normals[o2 + 2] += wn.z;
    }

    for (std::size_t v = 0; v < vertexCount; ++v) {
        const std::size_t o = v * 3;
        const romodel::Vec3 n = romodel::normalizeOrFallback(
            {normals[o], normals[o + 1], normals[o + 2]},
            {0.0f, 1.0f, 0.0f}
        );
        normals[o] = n.x;
        normals[o + 1] = n.y;
        normals[o + 2] = n.z;
    }

    env->ReleaseFloatArrayElements(verticesArr, verts, JNI_ABORT);
    env->ReleaseIntArrayElements(indicesArr, indices, JNI_ABORT);

    jfloatArray outArr = env->NewFloatArray(vertLen);
    if (outArr != nullptr) {
        env->SetFloatArrayRegion(outArr, 0, vertLen, normals.data());
    }
    return outArr;
}

JNIEXPORT jfloat JNICALL
Java_com_logosforgestudios_romodel_nativebridge_NativeMeshEngine_nativeRaycastMesh(
    JNIEnv* env,
    jobject /* thiz */,
    jfloatArray rayOriginArr,
    jfloatArray rayDirArr,
    jfloatArray verticesArr,
    jintArray indicesArr
) {
    if (rayOriginArr == nullptr || rayDirArr == nullptr ||
        verticesArr == nullptr || indicesArr == nullptr) {
        return -1.0f;
    }

    const jsize originLen = env->GetArrayLength(rayOriginArr);
    const jsize dirLen = env->GetArrayLength(rayDirArr);
    const jsize vertLen = env->GetArrayLength(verticesArr);
    const jsize idxLen = env->GetArrayLength(indicesArr);
    if (originLen < 3 || dirLen < 3 || vertLen < 9 || (vertLen % 3) != 0 || idxLen < 3) {
        return -1.0f;
    }

    jfloat* originPtr = env->GetFloatArrayElements(rayOriginArr, nullptr);
    jfloat* dirPtr = env->GetFloatArrayElements(rayDirArr, nullptr);
    jfloat* verts = env->GetFloatArrayElements(verticesArr, nullptr);
    jint* indices = env->GetIntArrayElements(indicesArr, nullptr);
    if (originPtr == nullptr || dirPtr == nullptr || verts == nullptr || indices == nullptr) {
        if (originPtr != nullptr) env->ReleaseFloatArrayElements(rayOriginArr, originPtr, JNI_ABORT);
        if (dirPtr != nullptr) env->ReleaseFloatArrayElements(rayDirArr, dirPtr, JNI_ABORT);
        if (verts != nullptr) env->ReleaseFloatArrayElements(verticesArr, verts, JNI_ABORT);
        if (indices != nullptr) env->ReleaseIntArrayElements(indicesArr, indices, JNI_ABORT);
        return -1.0f;
    }

    const romodel::Vec3 rayOrigin(originPtr[0], originPtr[1], originPtr[2]);
    const romodel::Vec3 rawDir(dirPtr[0], dirPtr[1], dirPtr[2]);
    const float rawDirLenSq = romodel::lengthSq(rawDir);

    float closestT = std::numeric_limits<float>::max();
    bool hasHit = false;

    if (rawDirLenSq > 1e-12f) {
        const romodel::Vec3 rayDir = rawDir * (1.0f / std::sqrt(rawDirLenSq));
        const romodel::Vec3 invDir = romodel::safeInvDir(rayDir);
        const std::size_t vertexCount = static_cast<std::size_t>(vertLen / 3);

        // Fast AABB early-out before scanning triangles
        romodel::AABB meshBounds;
        for (std::size_t v = 0; v < vertexCount; ++v) {
            const std::size_t o = v * 3;
            meshBounds.expand({verts[o], verts[o + 1], verts[o + 2]});
        }
        float boxT = 0.0f;
        if (meshBounds.intersectRay(rayOrigin, invDir, closestT, boxT)) {
            for (jsize i = 0; i + 2 < idxLen; i += 3) {
                const jint i0 = indices[i];
                const jint i1 = indices[i + 1];
                const jint i2 = indices[i + 2];
                if (i0 < 0 || i1 < 0 || i2 < 0 ||
                    static_cast<std::size_t>(i0) >= vertexCount ||
                    static_cast<std::size_t>(i1) >= vertexCount ||
                    static_cast<std::size_t>(i2) >= vertexCount) {
                    continue;
                }
                const std::size_t o0 = static_cast<std::size_t>(i0) * 3;
                const std::size_t o1 = static_cast<std::size_t>(i1) * 3;
                const std::size_t o2 = static_cast<std::size_t>(i2) * 3;

                float hitT = 0.0f;
                if (romodel::intersectRayTriangle(
                        rayOrigin,
                        rayDir,
                        {verts[o0], verts[o0 + 1], verts[o0 + 2]},
                        {verts[o1], verts[o1 + 1], verts[o1 + 2]},
                        {verts[o2], verts[o2 + 1], verts[o2 + 2]},
                        hitT
                    )) {
                    if (hitT >= 0.0f && hitT < closestT) {
                        closestT = hitT;
                        hasHit = true;
                    }
                }
            }
        }
    }

    env->ReleaseFloatArrayElements(rayOriginArr, originPtr, JNI_ABORT);
    env->ReleaseFloatArrayElements(rayDirArr, dirPtr, JNI_ABORT);
    env->ReleaseFloatArrayElements(verticesArr, verts, JNI_ABORT);
    env->ReleaseIntArrayElements(indicesArr, indices, JNI_ABORT);
    return hasHit ? closestT : -1.0f;
}

JNIEXPORT jfloatArray JNICALL
Java_com_logosforgestudios_romodel_nativebridge_NativeMeshEngine_nativeApplySculptBrush(
    JNIEnv* env,
    jobject /* thiz */,
    jfloatArray verticesArr,
    jfloatArray normalsArr,
    jfloatArray hitPosArr,
    jint brushType,
    jfloat radius,
    jfloat strength
) {
    if (verticesArr == nullptr || normalsArr == nullptr || hitPosArr == nullptr) {
        return env->NewFloatArray(0);
    }
    const jsize vertLen = env->GetArrayLength(verticesArr);
    const jsize normLen = env->GetArrayLength(normalsArr);
    const jsize hitLen = env->GetArrayLength(hitPosArr);
    if (vertLen < 3 || (vertLen % 3) != 0 || normLen < vertLen || hitLen < 3) {
        return env->NewFloatArray(0);
    }

    jfloat* verts = env->GetFloatArrayElements(verticesArr, nullptr);
    jfloat* norms = env->GetFloatArrayElements(normalsArr, nullptr);
    jfloat* hitPtr = env->GetFloatArrayElements(hitPosArr, nullptr);
    if (verts == nullptr || norms == nullptr || hitPtr == nullptr) {
        if (verts != nullptr) env->ReleaseFloatArrayElements(verticesArr, verts, JNI_ABORT);
        if (norms != nullptr) env->ReleaseFloatArrayElements(normalsArr, norms, JNI_ABORT);
        if (hitPtr != nullptr) env->ReleaseFloatArrayElements(hitPosArr, hitPtr, JNI_ABORT);
        return env->NewFloatArray(0);
    }

    const std::size_t vertexCount = static_cast<std::size_t>(vertLen / 3);
    std::vector<float> result(verts, verts + vertLen);

    if (radius > romodel::kEpsilon && std::fabs(strength) > 1e-7f) {
        const romodel::Vec3 hitPos(hitPtr[0], hitPtr[1], hitPtr[2]);
        const float radiusSq = radius * radius;
        std::vector<std::size_t> affectedIndices;
        std::vector<float> affectedWeights;
        affectedIndices.reserve(vertexCount / 4 + 16);
        affectedWeights.reserve(vertexCount / 4 + 16);

        romodel::Vec3 weightedPosSum(0.0f, 0.0f, 0.0f);
        romodel::Vec3 weightedNormSum(0.0f, 0.0f, 0.0f);
        float totalWeight = 0.0f;

        for (std::size_t v = 0; v < vertexCount; ++v) {
            const std::size_t o = v * 3;
            const romodel::Vec3 pos(verts[o], verts[o + 1], verts[o + 2]);
            const float dSq = romodel::lengthSq(pos - hitPos);
            if (dSq >= radiusSq) continue;
            const float w = romodel::evalFalloff(std::sqrt(dSq), radius, romodel::kFalloffSmooth);
            if (w <= 0.0f) continue;

            affectedIndices.push_back(v);
            affectedWeights.push_back(w);
            weightedPosSum += pos * w;
            weightedNormSum += romodel::Vec3(norms[o], norms[o + 1], norms[o + 2]) * w;
            totalWeight += w;
        }

        if (!affectedIndices.empty() && totalWeight > romodel::kEpsilon) {
            const romodel::Vec3 planeCenter = weightedPosSum / totalWeight;
            const romodel::Vec3 avgNormal = romodel::normalizeOrFallback(weightedNormSum, {0.0f, 1.0f, 0.0f});
            const std::size_t nAff = affectedIndices.size();

            switch (brushType) {
                case romodel::kBrushGrab:
                case romodel::kBrushDraw: {
                    for (std::size_t i = 0; i < nAff; ++i) {
                        const std::size_t o = affectedIndices[i] * 3;
                        const float delta = strength * affectedWeights[i];
                        result[o] += avgNormal.x * delta;
                        result[o + 1] += avgNormal.y * delta;
                        result[o + 2] += avgNormal.z * delta;
                    }
                    break;
                }
                case romodel::kBrushInflate: {
                    for (std::size_t i = 0; i < nAff; ++i) {
                        const std::size_t o = affectedIndices[i] * 3;
                        const romodel::Vec3 n = romodel::normalizeOrFallback(
                            {norms[o], norms[o + 1], norms[o + 2]},
                            avgNormal
                        );
                        const float delta = strength * affectedWeights[i];
                        result[o] += n.x * delta;
                        result[o + 1] += n.y * delta;
                        result[o + 2] += n.z * delta;
                    }
                    break;
                }
                case romodel::kBrushSmooth: {
                    // O(N) spatial-hash neighborhood relaxation (fixes previous O(N^2) bottleneck)
                    romodel::applyStatelessSmoothHashGrid(
                        verts, affectedIndices, affectedWeights, planeCenter, radius, strength, result
                    );
                    break;
                }
                case romodel::kBrushCrease: {
                    for (std::size_t i = 0; i < nAff; ++i) {
                        const std::size_t o = affectedIndices[i] * 3;
                        const float w = affectedWeights[i];
                        const romodel::Vec3 pos(verts[o], verts[o + 1], verts[o + 2]);
                        const romodel::Vec3 n = romodel::normalizeOrFallback(
                            {norms[o], norms[o + 1], norms[o + 2]},
                            avgNormal
                        );
                        const romodel::Vec3 toCenter = hitPos - pos;
                        const romodel::Vec3 tangentPinch = toCenter - n * romodel::dot(toCenter, n);
                        const float pinchFactor = romodel::clampf(strength * w * 0.35f, -0.5f, 0.5f);
                        const romodel::Vec3 updated = pos + tangentPinch * pinchFactor - n * (strength * w * 0.5f);
                        result[o] = updated.x;
                        result[o + 1] = updated.y;
                        result[o + 2] = updated.z;
                    }
                    break;
                }
                case romodel::kBrushFlatten: {
                    for (std::size_t i = 0; i < nAff; ++i) {
                        const std::size_t o = affectedIndices[i] * 3;
                        const romodel::Vec3 pos(verts[o], verts[o + 1], verts[o + 2]);
                        const float signedDist = romodel::dot(pos - planeCenter, avgNormal);
                        const float factor = romodel::clampf(std::fabs(strength) * affectedWeights[i], 0.0f, 1.0f);
                        const romodel::Vec3 flattened = pos - avgNormal * (signedDist * factor);
                        result[o] = flattened.x;
                        result[o + 1] = flattened.y;
                        result[o + 2] = flattened.z;
                    }
                    break;
                }
                default:
                    break;
            }
        }
    }

    env->ReleaseFloatArrayElements(verticesArr, verts, JNI_ABORT);
    env->ReleaseFloatArrayElements(normalsArr, norms, JNI_ABORT);
    env->ReleaseFloatArrayElements(hitPosArr, hitPtr, JNI_ABORT);

    jfloatArray outArr = env->NewFloatArray(vertLen);
    if (outArr != nullptr) {
        env->SetFloatArrayRegion(outArr, 0, vertLen, result.data());
    }
    return outArr;
}

// -----------------------------------------------------------------------------
// Persistent Zero-Alloc Native Sculpt & BVH Session JNI
// -----------------------------------------------------------------------------

JNIEXPORT jlong JNICALL
Java_com_logosforgestudios_romodel_nativebridge_NativeMeshEngine_nativeCreateSculptSession(
    JNIEnv* env,
    jobject /* thiz */,
    jfloatArray verticesArr,
    jintArray indicesArr,
    jfloatArray normalsArr,
    jfloatArray maskArr
) {
    if (verticesArr == nullptr || indicesArr == nullptr) return 0L;
    const jsize vertLen = env->GetArrayLength(verticesArr);
    const jsize idxLen = env->GetArrayLength(indicesArr);
    if (vertLen < 9 || (vertLen % 3) != 0 || idxLen < 3) return 0L;

    jfloat* verts = env->GetFloatArrayElements(verticesArr, nullptr);
    jint* indices = env->GetIntArrayElements(indicesArr, nullptr);
    jfloat* norms = (normalsArr != nullptr && env->GetArrayLength(normalsArr) == vertLen)
        ? env->GetFloatArrayElements(normalsArr, nullptr) : nullptr;
    jfloat* mask = (maskArr != nullptr && env->GetArrayLength(maskArr) == vertLen / 3)
        ? env->GetFloatArrayElements(maskArr, nullptr) : nullptr;

    auto* session = new romodel::SculptSession();
    session->init(
        verts,
        static_cast<std::size_t>(vertLen),
        indices,
        static_cast<std::size_t>(idxLen),
        norms,
        mask
    );

    env->ReleaseFloatArrayElements(verticesArr, verts, JNI_ABORT);
    env->ReleaseIntArrayElements(indicesArr, indices, JNI_ABORT);
    if (norms != nullptr) env->ReleaseFloatArrayElements(normalsArr, norms, JNI_ABORT);
    if (mask != nullptr) env->ReleaseFloatArrayElements(maskArr, mask, JNI_ABORT);
    return reinterpret_cast<jlong>(session);
}

JNIEXPORT void JNICALL
Java_com_logosforgestudios_romodel_nativebridge_NativeMeshEngine_nativeDestroySculptSession(
    JNIEnv* /* env */,
    jobject /* thiz */,
    jlong handle
) {
    if (handle == 0L) return;
    delete reinterpret_cast<romodel::SculptSession*>(handle);
}

JNIEXPORT void JNICALL
Java_com_logosforgestudios_romodel_nativebridge_NativeMeshEngine_nativeUpdateSculptMesh(
    JNIEnv* env,
    jobject /* thiz */,
    jlong handle,
    jfloatArray verticesArr,
    jfloatArray normalsArr,
    jfloatArray maskArr
) {
    if (handle == 0L || verticesArr == nullptr) return;
    auto* session = reinterpret_cast<romodel::SculptSession*>(handle);
    const jsize vertLen = env->GetArrayLength(verticesArr);
    jfloat* verts = env->GetFloatArrayElements(verticesArr, nullptr);
    jfloat* norms = (normalsArr != nullptr && env->GetArrayLength(normalsArr) >= vertLen)
        ? env->GetFloatArrayElements(normalsArr, nullptr) : nullptr;
    jfloat* mask = (maskArr != nullptr && static_cast<std::size_t>(env->GetArrayLength(maskArr)) >= session->vertexCount)
        ? env->GetFloatArrayElements(maskArr, nullptr) : nullptr;

    session->updateState(verts, static_cast<std::size_t>(vertLen), norms, mask);

    env->ReleaseFloatArrayElements(verticesArr, verts, JNI_ABORT);
    if (norms != nullptr) env->ReleaseFloatArrayElements(normalsArr, norms, JNI_ABORT);
    if (mask != nullptr) env->ReleaseFloatArrayElements(maskArr, mask, JNI_ABORT);
}

JNIEXPORT void JNICALL
Java_com_logosforgestudios_romodel_nativebridge_NativeMeshEngine_nativeBeginSculptStroke(
    JNIEnv* /* env */,
    jobject /* thiz */,
    jlong handle,
    jfloat hx, jfloat hy, jfloat hz,
    jfloat nx, jfloat ny, jfloat nz,
    jint brushType,
    jfloat radius,
    jint falloffType,
    jint symmetryFlags,
    jint radialCount,
    jboolean frontFacesOnly
) {
    if (handle == 0L) return;
    auto* session = reinterpret_cast<romodel::SculptSession*>(handle);
    session->beginStroke(
        {hx, hy, hz}, {nx, ny, nz}, brushType, radius, falloffType,
        symmetryFlags, radialCount, frontFacesOnly == JNI_TRUE
    );
}

JNIEXPORT jint JNICALL
Java_com_logosforgestudios_romodel_nativebridge_NativeMeshEngine_nativeApplySculptDab(
    JNIEnv* /* env */,
    jobject /* thiz */,
    jlong handle,
    jfloat hx, jfloat hy, jfloat hz,
    jfloat dx, jfloat dy, jfloat dz,
    jfloat nx, jfloat ny, jfloat nz,
    jint brushType,
    jfloat radius,
    jfloat strength,
    jint falloffType,
    jboolean invert,
    jint symmetryFlags,
    jint radialCount,
    jboolean frontFacesOnly,
    jfloat autoSmoothStrength
) {
    if (handle == 0L) return 0;
    auto* session = reinterpret_cast<romodel::SculptSession*>(handle);
    return session->applyDab(
        {hx, hy, hz},
        {dx, dy, dz},
        {nx, ny, nz},
        brushType,
        radius,
        strength,
        falloffType,
        invert == JNI_TRUE,
        symmetryFlags,
        radialCount,
        frontFacesOnly == JNI_TRUE,
        autoSmoothStrength
    );
}

JNIEXPORT void JNICALL
Java_com_logosforgestudios_romodel_nativebridge_NativeMeshEngine_nativeEndSculptStroke(
    JNIEnv* /* env */,
    jobject /* thiz */,
    jlong handle
) {
    if (handle == 0L) return;
    reinterpret_cast<romodel::SculptSession*>(handle)->endStroke();
}

JNIEXPORT jboolean JNICALL
Java_com_logosforgestudios_romodel_nativebridge_NativeMeshEngine_nativeRaycastSession(
    JNIEnv* env,
    jobject /* thiz */,
    jlong handle,
    jfloat ox, jfloat oy, jfloat oz,
    jfloat dx, jfloat dy, jfloat dz,
    jfloatArray outHit8
) {
    if (handle == 0L || outHit8 == nullptr || env->GetArrayLength(outHit8) < 8) {
        return JNI_FALSE;
    }
    auto* session = reinterpret_cast<romodel::SculptSession*>(handle);
    float t = -1.0f;
    romodel::Vec3 hp, hn;
    int32_t tri = -1;
    if (!session->raycast({ox, oy, oz}, {dx, dy, dz}, t, hp, hn, tri)) {
        return JNI_FALSE;
    }
    const float packed[8] = {t, hp.x, hp.y, hp.z, hn.x, hn.y, hn.z, static_cast<float>(tri)};
    env->SetFloatArrayRegion(outHit8, 0, 8, packed);
    return JNI_TRUE;
}

JNIEXPORT void JNICALL
Java_com_logosforgestudios_romodel_nativebridge_NativeMeshEngine_nativeCopySessionData(
    JNIEnv* env,
    jobject /* thiz */,
    jlong handle,
    jfloatArray outVertices,
    jfloatArray outNormals,
    jfloatArray outMask
) {
    if (handle == 0L) return;
    auto* session = reinterpret_cast<romodel::SculptSession*>(handle);
    if (outVertices != nullptr && static_cast<std::size_t>(env->GetArrayLength(outVertices)) >= session->vertices.size()) {
        env->SetFloatArrayRegion(outVertices, 0, static_cast<jsize>(session->vertices.size()), session->vertices.data());
    }
    if (outNormals != nullptr && static_cast<std::size_t>(env->GetArrayLength(outNormals)) >= session->normals.size()) {
        env->SetFloatArrayRegion(outNormals, 0, static_cast<jsize>(session->normals.size()), session->normals.data());
    }
    if (outMask != nullptr && static_cast<std::size_t>(env->GetArrayLength(outMask)) >= session->mask.size()) {
        env->SetFloatArrayRegion(outMask, 0, static_cast<jsize>(session->mask.size()), session->mask.data());
    }
}

JNIEXPORT void JNICALL
Java_com_logosforgestudios_romodel_nativebridge_NativeMeshEngine_nativeClearMask(
    JNIEnv* /* env */,
    jobject /* thiz */,
    jlong handle
) {
    if (handle == 0L) return;
    reinterpret_cast<romodel::SculptSession*>(handle)->clearMask();
}

JNIEXPORT void JNICALL
Java_com_logosforgestudios_romodel_nativebridge_NativeMeshEngine_nativeInvertMask(
    JNIEnv* /* env */,
    jobject /* thiz */,
    jlong handle
) {
    if (handle == 0L) return;
    reinterpret_cast<romodel::SculptSession*>(handle)->invertMask();
}

JNIEXPORT void JNICALL
Java_com_logosforgestudios_romodel_nativebridge_NativeMeshEngine_nativeSmoothMask(
    JNIEnv* /* env */,
    jobject /* thiz */,
    jlong handle,
    jint iterations
) {
    if (handle == 0L) return;
    reinterpret_cast<romodel::SculptSession*>(handle)->smoothMask(iterations);
}

JNIEXPORT void JNICALL
Java_com_logosforgestudios_romodel_nativebridge_NativeMeshEngine_nativeTaubinSmoothSession(
    JNIEnv* /* env */,
    jobject /* thiz */,
    jlong handle,
    jfloat lambda,
    jfloat mu,
    jint iterations
) {
    if (handle == 0L) return;
    reinterpret_cast<romodel::SculptSession*>(handle)->applyTaubinSmooth(lambda, mu, iterations);
}

JNIEXPORT jboolean JNICALL
Java_com_logosforgestudios_romodel_nativebridge_NativeMeshEngine_nativeCopySessionToDirectBuffers(
    JNIEnv* env,
    jobject /* thiz */,
    jlong handle,
    jobject posByteBuf,
    jobject normByteBuf,
    jobject maskByteBuf
) {
    if (handle == 0L) return JNI_FALSE;
    auto* session = reinterpret_cast<romodel::SculptSession*>(handle);
    if (posByteBuf != nullptr) {
        void* dst = env->GetDirectBufferAddress(posByteBuf);
        const jlong cap = env->GetDirectBufferCapacity(posByteBuf);
        const std::size_t bytes = session->vertices.size() * sizeof(float);
        if (dst != nullptr && cap >= static_cast<jlong>(bytes)) {
            std::memcpy(dst, session->vertices.data(), bytes);
        }
    }
    if (normByteBuf != nullptr) {
        void* dst = env->GetDirectBufferAddress(normByteBuf);
        const jlong cap = env->GetDirectBufferCapacity(normByteBuf);
        const std::size_t bytes = session->normals.size() * sizeof(float);
        if (dst != nullptr && cap >= static_cast<jlong>(bytes)) {
            std::memcpy(dst, session->normals.data(), bytes);
        }
    }
    if (maskByteBuf != nullptr) {
        void* dst = env->GetDirectBufferAddress(maskByteBuf);
        const jlong cap = env->GetDirectBufferCapacity(maskByteBuf);
        const std::size_t bytes = session->mask.size() * sizeof(float);
        if (dst != nullptr && cap >= static_cast<jlong>(bytes)) {
            std::memcpy(dst, session->mask.data(), bytes);
        }
    }
    return JNI_TRUE;
}

}  // extern "C"
#endif  // ROMODEL_NO_JNI
