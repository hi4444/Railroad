# Region file (`.mca`)

- 32 × 32 chunks, all ints big-endian, sector = 4096 bytes
- Slot `i`: `x = i % 32`, `z = i / 32`

```
byte 0      ┌──────────────────────────────┐
            │ location table (1024 ints)   │ sector 0
byte 4096   ├──────────────────────────────┤
            │ timestamp table (1024 ints)  │ sector 1
byte 8192   ├──────────────────────────────┤
            │ CHUNK  (sectors 2, 3, 4)     │ ← table[slot] = 515 → sector 2, 3 sectors
            │  int length                  │
            │  byte compression            │
            │  compressed NBT              │
            │  unused padding              │
byte 20480  ├──────────────────────────────┤
            │ more chunks, any order       │
            └──────────────────────────────┘
```

**Location int**
- `loc >>> 8` = start sector (byte `offset * 4096`)
- `loc & 0xFF` = sector count
- `0` = no chunk
- Example: start 2, 3 sectors → `(2 << 8) | 3` = `0x000203` = `515`

**Timestamp int:** last save, Unix seconds

**Chunk at `offset * 4096`**
- int length (includes the next byte)
- byte compression: 1 GZip, 2 Zlib, 3 none (`0x80` = stored in `c.X.Z.mcc`)
- `length - 1` bytes of compressed NBT
- Rest of the last sector is padding; chunks always use whole sectors

**Order and gaps:** chunks can be anywhere after sector 1. A chunk that grows when saved can move, leaving unused
sectors behind, so always find chunks through the location table.

**World chunk:** `regionX * 32 + x`, `regionZ * 32 + z` (region from `r.X.Z.mca`)
