@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

// Small frames never allocate a hash table. Larger palettes get bounded, frame-local lookup: a collision
// may miss and reserve another immutable slot, but can never choose another draw's constants.
internal fun webGpuSceneLookup(): JsAny = js("""(() => {
    const hot = new Array(8);
    let used = 0, table = null, indexed = false, pending = 0;
    const matches = (slot,x,y,z,w) => slot && slot.x === x && slot.y === y && slot.z === z && slot.w === w;
    const bucket = (x,y,z,w) => {
        let hash = Math.imul(x,0x9e3779b1) ^ Math.imul(y,0x85ebca77) ^ Math.imul(z,0xc2b2ae3d) ^ Math.imul(w,0x27d4eb2f);
        hash = Math.imul(hash ^ (hash >>> 16),0x85ebca6b);
        const first = (hash ^ (hash >>> 13)) & (table.length - 1);
        for (let probe=0; probe<8; ++probe) {
            const index = (first + probe) & (table.length - 1), slot = table[index];
            if (!slot || matches(slot,x,y,z,w)) return index;
        }
        return first;
    };
    return {
        reset() { used = 0; indexed = false; },
        find(x,y,z,w) {
            if (!indexed) {
                for (let i=0; i<used; ++i) if (matches(hot[i],x,y,z,w)) return hot[i];
                if (used < hot.length) return null;
                if (table) table.fill(null); else table = new Array(256);
                for (const slot of hot) table[bucket(slot.x,slot.y,slot.z,slot.w)] = slot;
                indexed = true;
            }
            pending = bucket(x,y,z,w);
            const slot = table[pending];
            return matches(slot,x,y,z,w) ? slot : null;
        },
        remember(slot) {
            if (indexed) table[pending] = slot; else hot[used++] = slot;
        },
        clear() { table = null; hot.fill(null); used = 0; indexed = false; }
    };
})""")
