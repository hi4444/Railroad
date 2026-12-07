# Minecraft Region File Format (`.mca`)

A region file stores a 32×32 area of chunks (1024 chunks total). Region files use 4096-byte sectors and contain an 8192-byte header followed by chunk data. The whole file is padded to a multiple of 4096 bytes.

File name format:

```text
r.<regionX>.<regionZ>.mca
```

Examples:

```text
r.0.0.mca
r.3.-2.mca
r.-1.4.mca
```

Worlds from before Minecraft 1.2 used `.mcr` files (McRegion). They have the same header but different chunk contents.

---

## File Layout

```text
byte 0
┌──────────────────────────────┐
│ Location Table               │ Sector 0
│ 1024 entries × 4 bytes       │
├──────────────────────────────┤
│ Timestamp Table              │ Sector 1
│ 1024 entries × 4 bytes       │
├──────────────────────────────┤
│ Chunk Data                   │ Sector 2+
│ Chunk Data                   │
│ Free Space                   │
└──────────────────────────────┘
```

Sector size:

```text
4096 bytes
```

Header size:

```text
8192 bytes
```

All integer values are stored as big-endian.

---

## Location Table

The first 4096 bytes contain 1024 location entries.

Each entry is 4 bytes:

```text
+----------------------+--------------+
| Sector Offset (3 B)  | Count (1 B)  |
+----------------------+--------------+
```

The first three bytes store the starting sector of the chunk.

The final byte stores the number of sectors allocated to the chunk.

A location entry is commonly read as a single 32-bit value:

```java
int location;
```

Decoded as:

```java
sectorOffset = location >>> 8;
sectorCount  = location & 0xFF;
```

Equivalent bit layout:

```text
31                              8 7      0
+--------------------------------+--------+
|      sector offset (24 bits)   | count  |
+--------------------------------+--------+
```

### Example

Bytes:

```text
00 00 02 03
```

Value:

```java
location = 0x00000203;
location = 515;
```

Decoded:

```java
sectorOffset = 2;
sectorCount  = 3;
```

Meaning:

```text
Chunk begins at sector 2.
Chunk occupies 3 sectors.
```

Byte offset:

```java
2 * 4096 = 8192
```

The chunk data begins at byte:

```text
8192
```

### Empty Entry

```text
00 00 00 00
```

indicates:

```text
No chunk data is present.
```

### Invalid Entry

Sectors 0 and 1 are the header, so a real chunk never starts below sector 2. A non-empty entry with an offset below 2, or one that points past the end of the file, means the file is corrupt.

---

## Chunk Indexing

A region contains 1024 possible chunk slots.

For a slot index:

```java
i = 0..1023
```

Local chunk coordinates are:

```java
x = i % 32;
z = i / 32;
```

The lookup formula used by Minecraft is:

```java
index = (x & 31) + (z & 31) * 32;
```

Using `& 31` correctly handles negative chunk coordinates.

Examples:

```java
(0,0)   -> 0
(1,0)   -> 1
(31,0)  -> 31
(0,1)   -> 32
(31,31) -> 1023
```

---

## Timestamp Table

The second sector contains 1024 timestamps.

Each entry is a 4-byte integer:

```java
int timestamp;
```

Format:

```text
Unix timestamp (seconds)
```

Definition:

```text
Seconds elapsed since
1970-01-01 00:00:00 UTC
```

The timestamp records the last save time of the corresponding chunk.

---

## Locating a Chunk

Given a location entry:

```java
sectorOffset = location >>> 8;
```

The byte position of the chunk is:

```java
byteOffset = sectorOffset * 4096;
```

Chunk data must always be located through the location table.

Chunks are not guaranteed to be stored in coordinate order.

---

## Chunk Structure

At:

```java
sectorOffset * 4096
```

the chunk record begins.

Layout:

```text
+----------------------+
| Length (4 bytes)     |
+----------------------+
| Compression (1 byte) |
+----------------------+
| Chunk Data           |
+----------------------+
| Padding              |
+----------------------+
```

---

## Length Field

The first four bytes are:

```java
int length;
```

The length value includes:

```text
Compression byte
+
Compressed chunk data
```

The length value does not include the 4-byte length field itself.

### Example

Bytes:

```text
00 00 04 D3
```

Value:

```java
length = 1235;
```

Data layout:

```text
1 byte compression type
1234 bytes payload
```

Because:

```java
1235 - 1 = 1234
```

---

## Compression Type

Immediately after the length field:

```java
byte compressionType;
```

Values:

```text
1   = GZip
2   = Zlib
3   = Uncompressed
4   = LZ4 (Minecraft 1.20.5 and newer)
127 = Custom (followed by a namespaced string naming the algorithm)
```

Most region files use:

```text
2 (Zlib)
```

Zlib is the default. Servers can choose another with the `region-file-compression` setting.

---

## External Chunks

The count byte can hold at most 255, so a chunk can use at most 255 sectors (about 1 MiB). A chunk bigger than that is stored in its own file:

```text
c.<chunkX>.<chunkZ>.mcc
```

The high bit of the compression byte marks this:

```text
compressionType & 0x80 != 0
```

Examples:

```text
0x81 = GZip external
0x82 = Zlib external
0x83 = Uncompressed external
0x84 = LZ4 external
```

The lower seven bits still identify the compression method.

The record in the region file then holds only:

```text
00 00 00 01   Length = 1 (just the compression byte)
82            Compression = Zlib, external
```

The `.mcc` file holds only the compressed data, with no length or compression header.

---

## Chunk Payload

After the compression byte come:

```java
length - 1
```

bytes of chunk data.

The data is compressed according to the compression type.

After decompression, the result is an NBT structure containing chunk information.

Typical root data (Minecraft 1.18 and newer):

```text
DataVersion
xPos
yPos
zPos
Status
sections[]        each: Y, block_states, biomes
block_entities
Heightmaps
structures
```

Before 1.18 these sit under a `Level` compound, and the section list is called `Sections`.

Since 1.17, entities are not stored in chunk files. They are in separate region files in the world's `entities/` folder.

Exact contents depend on Minecraft version.

---

## Sector Allocation

Chunks occupy whole sectors.

The number of sectors a chunk needs:

```java
sectorCount = ceil((length + 4) / 4096.0);
```

The `+ 4` is the length field itself.

Formula:

```java
allocatedBytes = sectorCount * 4096;
```

The payload rarely fills every allocated byte.

Example:

```java
length = 1235;
recordBytes = 1235 + 4 = 1239;
sectorCount = ceil(1239 / 4096.0) = 1;
```

Allocated:

```text
1 × 4096 = 4096 bytes
```

The chunk record occupies:

```text
1239 bytes
```

so:

```text
4096 - 1239 = 2857 bytes
```

remain unused.

---

## Padding

Any remaining space in the final allocated sector is padding.

Minecraft only reads:

```text
Length field
Compression field
Chunk payload
```

Padding bytes are ignored.

---

## Fragmentation

Chunks may move when saved.

Example:

```text
Chunk A -> sectors 2-4
Chunk B -> sectors 5-6
```

Chunk A grows:

```text
Chunk A -> sectors 20-25
Chunk B -> sectors 5-6
```

Sectors:

```text
2-4
```

become unused.

As chunks are relocated, gaps can appear throughout the file.

For this reason, chunk locations must always be determined from the location table.

---

## Region Coordinates

Region coordinates are encoded in the filename:

```text
r.<regionX>.<regionZ>.mca
```

Example:

```text
r.3.-2.mca
```

gives:

```java
regionX = 3;
regionZ = -2;
```

Each region contains:

```text
32 × 32 chunks
```

---

## Chunk Coordinates Within a Region

Given world chunk coordinates:

```java
chunkX;
chunkZ;
```

local coordinates are:

```java
localX = chunkX & 31;
localZ = chunkZ & 31;
```

Region coordinates are:

```java
regionX = chunkX >> 5;
regionZ = chunkZ >> 5;
```

Equivalent to:

```java
regionX = floor(chunkX / 32);
regionZ = floor(chunkZ / 32);
```

---

## World Chunk Coordinates

Given:

```java
regionX;
regionZ;
localX;
localZ;
```

world chunk coordinates are:

```java
chunkX = regionX * 32 + localX;
chunkZ = regionZ * 32 + localZ;
```

Example:

```text
File: r.3.-2.mca
Local Chunk: (5,1)
```

Result:

```java
chunkX = 101;
chunkZ = -63;
```

---

## Worked Example

Location entry:

```text
00 00 02 01
```

Interpretation:

```java
location     = 513;
sectorOffset = 2;
sectorCount  = 1;
```

Chunk begins at:

```java
2 * 4096
=
8192
```

Chunk record:

```text
00 00 04 D3   Length = 1235
02            Compression = Zlib
```

Payload:

```text
1234 bytes compressed NBT data
```

Allocated space:

```java
1 * 4096
=
4096 bytes
```

Used:

```text
1239 bytes
```

Remaining bytes:

```text
Padding (2857 bytes)
```

---

## Reference Formulas

```java
sectorOffset = location >>> 8;
sectorCount  = location & 0xFF;

byteOffset = sectorOffset * 4096;

sectorsNeeded = ceil((length + 4) / 4096.0);

index = (x & 31) + (z & 31) * 32;

x = index % 32;
z = index / 32;

localX = chunkX & 31;
localZ = chunkZ & 31;

regionX = chunkX >> 5;
regionZ = chunkZ >> 5;

chunkX = regionX * 32 + localX;
chunkZ = regionZ * 32 + localZ;
```
