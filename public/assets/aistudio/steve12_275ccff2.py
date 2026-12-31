#!/usr/bin/env python3
"""SteveAI untuk Minecraft PE 1.2.0 (protokol 137), jaga, tebang kayu, mode presiden, istana, dan dua bot.

Cara pakai (Termux):  python steve_bot12.py            (game di HP yang sama)
                      python steve_bot12.py 192.168.1.5   (game di HP lain)
Perintah di chat game: ikuti, diam, sini, jaga, tebang, tas, pedang, lompat, posisi, bantuan,
                       jadi presiden (lalu: kuasa,
                       bangun istana, pulang, batal)

Dua bot: SteveAI (Presiden) dan SteveWanitaAI (Ibu Negara).
  steve ... / pak ...  -> hanya Presiden        wanita ... / ibu ... -> hanya Ibu Negara
  semua ...            -> keduanya
  tanpa panggilan: ikuti, diam, sini, jaga, pulang, batal, lompat, hormat untuk keduanya,
                   perintah lain untuk Presiden.
Hanya butuh Python. Enkripsi memakai OpenSSL (libcrypto) yang sudah ikut
terpasang bersama Python di Termux; kalau tidak ketemu, dipakai AES buatan sendiri.
"""
import base64, ctypes, ctypes.util, operator, hashlib, heapq, json, math, os, random, secrets, shutil, socket, struct, subprocess, sys, threading, time, uuid, zlib
from collections import deque

VERSI = "35"
NAMA = "SteveAI"
NAMA_WANITA = "SteveWanitaAI"
NAMA_BOT = {NAMA, NAMA_WANITA}
PANGGILAN_WANITA = ("stevewanitaai ", "stevewanita ", "steve wanita ", "wanita ", "ibu ")
PANGGILAN_PRIA = ("steveai ", "steve ", "pak ")
# perintah tanpa panggilan yang berlaku untuk dua-duanya
BERSAMA = {"tiru mati", "muncul", "minggir", "hentikan", "ikuti", "ikut", "ikut aku", "follow", "diam", "tunggu", "stop", "berhenti", "sini",
           "kemari", "ke sini", "jaga", "jaga aku", "jaga saya", "pulang", "pulang ke istana",
           "batal", "lompat", "hormat", "salam"}
PROTOKOL = 137
MTU = 1400
MATA = 1.62                     # y yang dikirim game = telapak kaki + 1.62
MAGIC = bytes.fromhex("00ffff00fefefefefdfdfdfd12345678")
# monster yang diserang saat jaga (enderman dan zombie pigman sengaja tidak diusik)
MONSTER = {32: "zombie", 33: "creeper", 34: "skeleton", 35: "laba-laba", 37: "slime",
           39: "silverfish", 40: "laba-laba gua", 44: "zombie desa", 45: "penyihir", 46: "stray",
           47: "husk", 48: "wither skeleton"}
PEDANG = {276: ("berlian", 4), 267: ("besi", 3), 272: ("batu", 2), 268: ("kayu", 1), 283: ("emas", 1)}
UDARA = b"\x00"                 # slot kosong (tangan)
KAYU, DAUN = {17, 162}, {18, 161}
# kuasa presiden: kata di chat -> (perintah game, ucapan). {p} = nama pemberi perintah
KUASA = {
    "siang": (["time set day"], "Atas titah Presiden: jadilah siang!"),
    "malam": (["time set night"], "Atas titah Presiden: jadilah malam!"),
    "cerah": (["weather clear"], "Presiden melarang hujan hari ini."),
    "hujan": (["weather rain"], "Presiden mengizinkan hujan turun."),
    "bansos": (['give "{p}" bread 8', 'give "{p}" torch 16'], "Bansos dari Presiden untuk {p}: roti dan obor."),
    "senjata": (['give "{p}" iron_sword 1'], "Presiden menganugerahkan pedang besi kepada {p}."),
    "usir monster": (["kill @e[type=zombie]", "kill @e[type=skeleton]", "kill @e[type=creeper]",
                      "kill @e[type=spider]", "kill @e[type=zombie_villager]"],
                     "Semua monster diusir dari negara ini!"),
}
PIDATO = ["Rakyatku, jangan tebang pohon tanpa menanam lagi.",
          "Saya berjanji: tidak ada lagi creeper di dekat rumah warga.",
          "Kerja, kerja, kerja. Tebang, tebang, tebang.",
          "Negara kuat kalau rakyatnya punya obor yang cukup."]
BERKAS_ISTANA = os.path.expanduser("~/steveai_istana.json")
NOMOR_BLOK = {"cobblestone": 4, "log": 17, "sandstone": 24, "air": 0, "grass": 2, "planks": 5, "glass": 20, "wool": 35, "red_flower": 38,
              "gold_block": 41, "brick_block": 45, "bookshelf": 47, "fence": 85, "glowstone": 89,
              "stonebrick": 98, "quartz_block": 155, "carpet": 171}
# blok bawaan alam; kalau di lahan ada blok selain ini, istana tidak dibangun di situ
ALAMI = {0, 1, 2, 3, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 21, 24, 31, 32, 37, 38, 39, 40,
         56, 73, 74, 78, 79, 80, 81, 82, 83, 86, 99, 100, 103, 106, 110, 111, 127, 129, 159,
         161, 162, 172, 174, 175, 243}
# tempat di istana: (u = ke samping, tinggi, v = ke belakang)
TAHTA = (9, 2, 10)
TEMPAT = [("singgasana", TAHTA, "Dari singgasana ini saya memimpin negara."),
          ("rapat", (4, 1, 4), "Rapat kabinet dimulai. Agendanya: persediaan roti."),
          ("perpustakaan", (15, 1, 6), "Presiden juga harus rajin membaca."),
          ("teras", (9, 1, -2), "Selamat pagi, rakyatku!"),
          ("bendera", (5, 1, -5), "Hormat kepada Sang Merah Putih!"),
          ("taman", (13, 1, -5), "Bunga istana harus selalu rapi.")]


# tempat Ibu Negara
TAHTA_IBU = (8, 2, 10)
TEMPAT_IBU = [("taman", (5, 1, -5), "Bunganya cantik sekali pagi ini."),
              ("perpustakaan", (15, 1, 4), "Saya mau membaca sebentar."),
              ("teras", (7, 1, -2), "Selamat datang di istana kami."),
              ("rapat", (3, 1, 7), "Saya siapkan meja untuk tamu negara."),
              ("singgasana", TAHTA_IBU, "Ibu Negara mendampingi Presiden.")]


def denah_istana():
    """Daftar (u1, t1, v1, u2, t2, v2, blok, data), berurutan dari bawah ke atas."""
    d = []

    def kotak(u1, t1, v1, u2, t2, v2, blok, data=0, lebar=0):
        langkah = lebar or u2 - u1 + 1
        for u in range(u1, u2 + 1, langkah):
            d.append((u, t1, v1, min(u + langkah - 1, u2), t2, v2, blok, data))

    for t in (10, 7, 4, 1):                                  # bersihkan lahan, dari atas
        kotak(-2, t, -7, 20, t + 2, 14, "air")
    kotak(-2, 0, -7, 20, 0, 14, "grass")
    kotak(0, 0, 0, 18, 0, 12, "quartz_block", lebar=5)       # lantai
    kotak(2, 0, -3, 16, 0, -1, "stonebrick", lebar=5)        # teras
    kotak(8, 0, -7, 10, 0, -4, "stonebrick")                 # jalan masuk
    for u in (7, 11):
        kotak(u, 1, -6, u, 1, -4, "red_flower")
    kotak(8, 1, 0, 10, 1, 8, "carpet", 14)                   # karpet merah
    kotak(7, 1, 9, 11, 1, 11, "gold_block")                  # singgasana
    kotak(8, 2, 11, 10, 3, 11, "gold_block")
    kotak(2, 1, 5, 5, 1, 6, "planks")                        # meja rapat
    kotak(17, 1, 3, 17, 3, 9, "bookshelf")
    for t in (1, 3, 5):                                      # dinding, dua lapis sekali pasang
        atas = min(t + 1, 6)
        kotak(0, t, 0, 18, atas, 0, "quartz_block", lebar=5)
        kotak(0, t, 12, 18, atas, 12, "quartz_block", lebar=5)
        kotak(0, t, 1, 0, atas, 11, "quartz_block")
        kotak(18, t, 1, 18, atas, 11, "quartz_block")
    kotak(8, 1, 0, 10, 4, 0, "air")                          # pintu
    kotak(8, 1, 0, 10, 1, 0, "carpet", 14)
    for u in (2, 5, 12, 15):
        kotak(u, 2, 0, u + 1, 4, 0, "glass")
        kotak(u, 2, 12, u + 1, 4, 12, "glass")
    for v in (2, 5, 8):
        kotak(0, 2, v, 0, 4, v + 1, "glass")
        kotak(18, 2, v, 18, 4, v + 1, "glass")
    for u in (2, 5, 7, 11, 13, 16):                          # pilar depan
        kotak(u, 1, -3, u, 6, -3, "quartz_block")
    kotak(0, 7, -3, 18, 7, 12, "quartz_block", lebar=5)      # langit-langit
    for u in (3, 9, 15):
        for v in (3, 9):
            kotak(u, 7, v, u, 7, v, "glowstone")
    kotak(9, 7, -2, 9, 7, -2, "glowstone")
    kotak(1, 8, 1, 17, 8, 11, "brick_block", lebar=6)        # atap bertingkat
    kotak(3, 9, 3, 15, 9, 9, "brick_block", lebar=7)
    kotak(5, 10, 5, 13, 10, 7, "brick_block")
    kotak(3, 1, -6, 3, 9, -6, "fence")                       # tiang bendera
    kotak(4, 9, -6, 7, 9, -6, "wool", 14)                    # merah
    kotak(4, 8, -6, 7, 8, -6, "wool", 0)                     # putih
    return d


KAPAK = {271: 1.5, 286: 0.25, 275: 0.75, 258: 0.5, 279: 0.4}    # detik per batang
# blok yang bisa ditembus badan (udara, rumput, bunga, obor, salju tipis, dsb.)
TEMBUS = {171, 0, 6, 31, 32, 37, 38, 39, 40, 50, 59, 63, 66, 68, 69, 70, 72, 75, 76, 77, 78, 83,
          104, 105, 106, 141, 142, 171, 175, 244}
BAHAYA = {8, 9, 10, 11, 51, 81}              # air, lava, api, kaktus

# ───────────────────────── kurva P-384 (tanda tangan & ECDH) ─────────────────
P = 2**384 - 2**128 - 2**96 + 2**32 - 1
N = int("ffffffffffffffffffffffffffffffffffffffffffffffffc7634d81f4372ddf"
        "581a0db248b0a77aecec196accc52973", 16)
G = (int("aa87ca22be8b05378eb1c71ef320ad746e1d3b628ba79b9859f741e082542a38"
         "5502f25dbf55296c3a545e3872760ab7", 16),
     int("3617de4a96262c6f5d9e98bf9292dc29f8f41dbd289a147ce9da3113b5f0b8c0"
         "0a60b1ce1d7e819d7a431d7c90ea0e5f", 16))
DER = bytes.fromhex("3076301006072a8648ce3d020106052b8104002203620004")


def _dobel(a):
    x, y, z = a
    if not y or not z:
        return (0, 0, 0)
    d = z * z % P
    g = y * y % P
    b = x * g % P
    al = 3 * (x - d) * (x + d) % P
    x3 = (al * al - 8 * b) % P
    z3 = ((y + z) ** 2 - g - d) % P
    return (x3, (al * (4 * b - x3) - 8 * g * g) % P, z3)


def _tambah(a, b):
    if not a[2]:
        return b
    if not b[2]:
        return a
    z1, z2 = a[2] * a[2] % P, b[2] * b[2] % P
    u1, u2 = a[0] * z2 % P, b[0] * z1 % P
    s1, s2 = a[1] * z2 * b[2] % P, b[1] * z1 * a[2] % P
    if u1 == u2:
        return _dobel(a) if s1 == s2 else (0, 0, 0)
    h, r = (u2 - u1) % P, (s2 - s1) % P
    hh = h * h % P
    hhh, v = h * hh % P, u1 * hh % P
    x = (r * r - hhh - 2 * v) % P
    return (x, (r * (v - x) - s1 * hhh) % P, a[2] * b[2] * h % P)


def kali(k, titik):
    hasil, a = (0, 0, 0), (titik[0], titik[1], 1)
    for bit in bin(k)[2:]:
        hasil = _dobel(hasil)
        if bit == "1":
            hasil = _tambah(hasil, a)
    zi = pow(hasil[2], P - 2, P)
    return (hasil[0] * zi * zi % P, hasil[1] * zi * zi * zi % P)


def kunci_publik(d):
    x, y = kali(d, G)
    return base64.b64encode(DER + x.to_bytes(48, "big") + y.to_bytes(48, "big")).decode()


def tanda_tangan(d, data):
    z = int.from_bytes(hashlib.sha384(data).digest(), "big")
    while True:
        k = secrets.randbelow(N - 1) + 1
        r = kali(k, G)[0] % N
        s = pow(k, N - 2, N) * (z + r * d) % N
        if r and s:
            return r.to_bytes(48, "big") + s.to_bytes(48, "big")


def b64url(data):
    return base64.urlsafe_b64encode(data).rstrip(b"=")


def b64dek(s):
    s = s.strip().replace("-", "+").replace("_", "/")
    return base64.b64decode(s + "=" * (-len(s) % 4))


def jwt(d, pub, isi):
    kepala = json.dumps({"alg": "ES384", "x5u": pub}, separators=(",", ":"))
    badan = json.dumps(isi, separators=(",", ":"))
    pesan = b64url(kepala.encode()) + b"." + b64url(badan.encode())
    return (pesan + b"." + b64url(tanda_tangan(d, pesan))).decode()


# ───────────────────────── AES-256 CFB8 ──────────────────────────────────────
def _buat_tabel():
    exp, log, x = [0] * 512, [0] * 256, 1
    for i in range(255):
        exp[i], log[x] = x, i
        x ^= ((x << 1) ^ (0x11B if x & 0x80 else 0)) & 0x1FF
    for i in range(255, 512):
        exp[i] = exp[i - 255]
    sbox = []
    for i in range(256):
        b = exp[255 - log[i]] if i else 0
        s = 0x63
        for g in range(5):
            s ^= ((b << g) | (b >> (8 - g))) & 0xFF
        sbox.append(s)
    t0 = []
    for s in sbox:
        dua = ((s << 1) ^ (0x1B if s & 0x80 else 0)) & 0xFF
        t0.append(dua << 24 | s << 16 | s << 8 | (dua ^ s))
    putar = lambda t: [(v >> 8 | v << 24) & 0xFFFFFFFF for v in t]
    t1 = putar(t0)
    t2 = putar(t1)
    return sbox, t0, t1, t2, putar(t2)


SBOX, T0, T1, T2, T3 = _buat_tabel()


class CFB8Murni:
    def __init__(self, kunci, iv, enkripsi):
        w = list(struct.unpack(">8I", kunci))
        rcon = 1
        for i in range(8, 60):
            t = w[i - 1]
            if i % 4 == 0:
                if i % 8 == 0:
                    t = (t << 8 | t >> 24) & 0xFFFFFFFF
                t = (SBOX[t >> 24] << 24 | SBOX[t >> 16 & 255] << 16
                     | SBOX[t >> 8 & 255] << 8 | SBOX[t & 255])
                if i % 8 == 0:
                    t ^= rcon << 24
                    rcon <<= 1
            w.append(w[i - 8] ^ t)
        self.w, self.enkripsi = w, enkripsi
        self.reg = int.from_bytes(iv, "big")

    def proses(self, data):
        w, reg, enk = self.w, self.reg, self.enkripsi
        t0, t1, t2, t3, sb = T0, T1, T2, T3, SBOX
        keluar = bytearray(len(data))
        akhir, putaran = w[56] >> 24, range(4, 56, 4)
        mask = (1 << 128) - 1
        for n, byte in enumerate(data):
            a = (reg >> 96) ^ w[0]
            b = (reg >> 64 & 0xFFFFFFFF) ^ w[1]
            c = (reg >> 32 & 0xFFFFFFFF) ^ w[2]
            d = (reg & 0xFFFFFFFF) ^ w[3]
            for k in putaran:
                a, b, c, d = (
                    t0[a >> 24] ^ t1[b >> 16 & 255] ^ t2[c >> 8 & 255] ^ t3[d & 255] ^ w[k],
                    t0[b >> 24] ^ t1[c >> 16 & 255] ^ t2[d >> 8 & 255] ^ t3[a & 255] ^ w[k + 1],
                    t0[c >> 24] ^ t1[d >> 16 & 255] ^ t2[a >> 8 & 255] ^ t3[b & 255] ^ w[k + 2],
                    t0[d >> 24] ^ t1[a >> 16 & 255] ^ t2[b >> 8 & 255] ^ t3[c & 255] ^ w[k + 3])
            hasil = byte ^ sb[a >> 24] ^ akhir
            keluar[n] = hasil
            reg = ((reg << 8) & mask) | (hasil if enk else byte)
        self.reg = reg
        return bytes(keluar)

    def lewati(self, sandi):
        """CFB menyinkron sendiri: cukup simpan 16 byte sandi terakhir."""
        self.reg = ((self.reg << (8 * len(sandi))) | int.from_bytes(sandi, "big")) & ((1 << 128) - 1)


def _openssl(kunci, iv, enkripsi):
    """AES-256-CFB8 dari libcrypto lewat ctypes (cepat, tanpa memasang apa pun)."""
    calon = [sys.prefix + "/lib/libcrypto.so.3", "libcrypto.so.3",
             sys.prefix + "/lib/libcrypto.so", ctypes.util.find_library("crypto")]
    for nama in calon:
        if not nama:
            continue
        try:
            lib = ctypes.CDLL(nama)
            lib.EVP_CIPHER_CTX_new.restype = ctypes.c_void_p
            lib.EVP_aes_256_cfb8.restype = ctypes.c_void_p
            lib.EVP_CipherInit_ex.argtypes = [ctypes.c_void_p] * 3 + [ctypes.c_char_p] * 2 + [ctypes.c_int]
            lib.EVP_CipherUpdate.argtypes = [ctypes.c_void_p, ctypes.c_char_p,
                                             ctypes.POINTER(ctypes.c_int), ctypes.c_char_p, ctypes.c_int]
            ctx = lib.EVP_CIPHER_CTX_new()
            if not ctx or lib.EVP_CipherInit_ex(ctx, lib.EVP_aes_256_cfb8(), None,
                                                kunci, iv, int(enkripsi)) != 1:
                continue
        except (OSError, AttributeError):
            continue

        def proses(data, lib=lib, ctx=ctx):
            keluar = ctypes.create_string_buffer(len(data) + 16)
            n = ctypes.c_int()
            if lib.EVP_CipherUpdate(ctx, keluar, ctypes.byref(n), data, len(data)) != 1:
                raise ConnectionError("OpenSSL gagal mengenkripsi")
            return keluar.raw[:n.value]
        return proses
    return None


def buat_cfb8(kunci, iv, enkripsi):
    cepat = _openssl(kunci, iv, enkripsi)
    if cepat:
        # cocokkan dulu dengan AES buatan sendiri, supaya pustaka aneh tidak dipakai
        contoh = bytes(range(40))
        if _openssl(kunci, iv, enkripsi)(contoh) == CFB8Murni(kunci, iv, enkripsi).proses(contoh):
            return cepat, False
    murni = CFB8Murni(kunci, iv, enkripsi)
    return murni.proses, murni


# ───────────────────────── format data game ──────────────────────────────────
def uv(n):
    out = bytearray()
    while True:
        b = n & 127
        n >>= 7
        out.append(b | (128 if n else 0))
        if not n:
            return bytes(out)


def zz(n):                      # varint bertanda (zigzag)
    return uv(n << 1 if n >= 0 else (-n << 1) - 1)


def teks(s):
    b = s.encode() if isinstance(s, str) else s
    return uv(len(b)) + b


def vec(x, y, z):
    return struct.pack("<fff", x, y, z)


class Baca:
    def __init__(self, data):
        self.d, self.i = data, 0

    def ambil(self, n):
        if n < 0 or self.i + n > len(self.d):
            raise ValueError("paket terpotong")
        self.i += n
        return self.d[self.i - n:self.i]

    def byte(self):
        return self.ambil(1)[0]

    def uv(self):
        n = geser = 0
        while True:
            b = self.byte()
            n |= (b & 127) << geser
            if not b & 128:
                return n
            geser += 7
            if geser > 63:
                raise ValueError("varint rusak")

    def zz(self):
        n = self.uv()
        return (n >> 1) ^ -(n & 1)

    def teks(self):
        return self.ambil(self.uv()).decode("utf-8", "replace")

    def barang(self):
        """Baca satu slot barang: (id, byte mentahnya untuk dikirim balik)."""
        awal = self.i
        nomor = self.zz()
        if nomor > 0:
            self.zz()
            self.ambil(struct.unpack("<H", self.ambil(2))[0])
            for _ in range(2):
                for _ in range(max(self.zz(), 0)):
                    self.teks()
        return max(nomor, 0), self.d[awal:self.i]

    def f(self):
        return struct.unpack("<f", self.ambil(4))[0]

    def vec(self):
        return [self.f(), self.f(), self.f()]


def buat_skin(wanita=False):    # skin 64x32 sederhana mirip Steve
    px = bytearray(64 * 32 * 4)

    def kotak(x, y, l, t, warna):
        for j in range(y, y + t):
            for i in range(x, x + l):
                px[(j * 64 + i) * 4:(j * 64 + i) * 4 + 4] = bytes(warna) + b"\xff"
    kulit, rambut, baju, celana = (176, 126, 100), (60, 40, 20), (0, 160, 160), (50, 45, 130)
    kotak(0, 8, 32, 8, kulit); kotak(8, 0, 16, 8, rambut)          # kepala
    kotak(0, 8, 32, 2, rambut); kotak(24, 8, 8, 6, rambut)
    kotak(9, 12, 2, 1, (255, 255, 255)); kotak(13, 12, 2, 1, (255, 255, 255))
    kotak(10, 12, 1, 1, (70, 60, 150)); kotak(13, 12, 1, 1, (70, 60, 150))
    kotak(11, 14, 2, 1, rambut)
    kotak(0, 16, 16, 16, celana); kotak(16, 16, 24, 16, baju)      # kaki, badan
    kotak(40, 16, 16, 16, kulit); kotak(40, 16, 16, 8, baju)       # tangan
    if wanita:
        kulit, rambut, gaun = (222, 172, 140), (45, 25, 15), (200, 40, 110)
        kotak(0, 8, 32, 8, kulit); kotak(8, 0, 16, 8, rambut)      # kepala
        kotak(0, 8, 32, 2, rambut)
        kotak(0, 8, 8, 8, rambut); kotak(16, 8, 16, 8, rambut)     # rambut panjang
        kotak(8, 10, 1, 6, rambut); kotak(15, 10, 1, 6, rambut)
        for x in (9, 13):
            kotak(x, 12, 2, 1, (255, 255, 255))
        kotak(10, 12, 1, 1, (90, 50, 30)); kotak(13, 12, 1, 1, (90, 50, 30))
        kotak(11, 14, 2, 1, (190, 60, 80))                         # bibir
        kotak(16, 16, 24, 16, gaun)                                # baju
        kotak(0, 16, 16, 16, kulit); kotak(0, 20, 16, 6, gaun)     # kaki + rok
        kotak(0, 16, 12, 4, gaun); kotak(0, 29, 16, 3, (60, 30, 30))
        kotak(40, 16, 16, 16, kulit); kotak(40, 16, 16, 7, gaun)
    return bytes(px)


# ───────────────────────── RakNet ────────────────────────────────────────────
def le3(n):
    return n.to_bytes(3, "little")


def alamat(ip, port):
    return b"\x04" + bytes(~b & 255 for b in socket.inet_aton(ip)) + struct.pack(">H", port)


class RakNet:
    def __init__(self, host, port):
        self.tujuan = (socket.gethostbyname(host), port)
        self.sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        self.sock.connect(self.tujuan)
        self.sock.setsockopt(socket.SOL_SOCKET, socket.SO_RCVBUF, 1 << 21)
        self.versi, self.guid, self.mtu = 8, random.getrandbits(63), MTU
        self.seq = self.msg = self.urut = self.pecah_id = 0
        self.belum_ack, self.sudah, self.pecahan = {}, set(), {}
        self.giliran, self.tertahan = {}, {}     # urutan paket per saluran
        self.masuk = deque()
        self.terakhir = time.time()

    def mentah(self, d):
        try:
            self.sock.send(d)
        except OSError:
            pass

    def baca(self, tunggu):
        self.sock.settimeout(tunggu)
        try:
            return self.sock.recv(4096)
        except OSError:
            return b""

    def buka(self):
        ditolak, mulai = set(), time.time()
        while True:
            minta = b"\x05" + MAGIC + bytes([self.versi])
            self.mentah(minta + bytes(self.mtu - 28 - len(minta)))
            d = self.baca(0.5)
            if d[:1] == b"\x06":
                self.mtu = min(MTU, struct.unpack(">H", d[-2:])[0])
                break
            if d[:1] == b"\x19" and len(d) > 1:
                if d[1] in ditolak:
                    sys.exit("Versi RakNet ditolak game.")
                ditolak.add(d[1])
                self.versi = d[1]
                print("Memakai RakNet versi", d[1], flush=True)
                continue
            if time.time() - mulai > 10:
                mulai = time.time()
                print("Belum ada jawaban. Pastikan dunia 1.2.0 sedang terbuka (jangan di-pause).", flush=True)
            time.sleep(0.5)
        minta = b"\x07" + MAGIC + alamat(*self.tujuan) + struct.pack(">HQ", self.mtu, self.guid)
        for _ in range(20):
            self.mentah(minta)
            if self.baca(0.5)[:1] == b"\x08":
                break
        else:
            raise ConnectionError("tidak ada balasan sambungan")
        self.terakhir = time.time()
        self.kirim(b"\x09" + struct.pack(">QQ", self.guid, int(time.time() * 1000)) + b"\x00")

    def kirim(self, isi):       # reliable ordered, dipecah kalau kepanjangan
        maks = self.mtu - 60
        bagian = [isi[i:i + maks] for i in range(0, len(isi), maks)]
        urut = le3(self.urut) + b"\x00"
        self.urut += 1
        for n, b in enumerate(bagian):
            tanda = 0x60 | (0x10 if len(bagian) > 1 else 0)
            d = (b"\x84" + le3(self.seq) + bytes([tanda]) + struct.pack(">H", len(b) * 8)
                 + le3(self.msg) + urut)
            if len(bagian) > 1:
                d += struct.pack(">IHI", len(bagian), self.pecah_id & 0xFFFF, n)
            d += b
            self.belum_ack[self.seq] = (time.time(), d)
            self.seq += 1
            self.msg += 1
            self.mentah(d)
        if len(bagian) > 1:
            self.pecah_id += 1

    def ulangi(self):
        kini = time.time()
        for s, (t, d) in list(self.belum_ack.items()):
            if kini - t > 1.0:
                self.belum_ack[s] = (kini, d)
                self.mentah(d)

    def terima(self, tunggu):
        """Baca semua yang sudah datang (sekalian ACK), isi antrean self.masuk."""
        for i in range(200):
            d = self.baca(tunggu if i == 0 else 0.0005)
            if not d:
                return
            self.datagram(d)

    def datagram(self, d):
        self.terakhir = time.time()
        if d[0] in (0xC0, 0xA0):
            r = Baca(d[1:])
            for _ in range(struct.unpack(">H", r.ambil(2))[0]):
                tunggal = r.byte()
                a = b = int.from_bytes(r.ambil(3), "little")
                if not tunggal:
                    b = int.from_bytes(r.ambil(3), "little")
                for s in [s for s in self.belum_ack if a <= s <= b]:
                    if d[0] == 0xC0:
                        del self.belum_ack[s]
                    else:
                        self.mentah(self.belum_ack[s][1])
            return
        if not 0x80 <= d[0] <= 0x8F:
            return
        self.mentah(b"\xc0\x00\x01\x01" + d[1:4])
        i = 4
        while i + 3 <= len(d):
            tanda = d[i]
            jenis = tanda >> 5
            panjang = (struct.unpack(">H", d[i + 1:i + 3])[0] + 7) // 8
            i += 3
            nomor = urut = None
            if jenis in (2, 3, 4, 6, 7):
                nomor = int.from_bytes(d[i:i + 3], "little")
                i += 3
            if jenis in (1, 4):
                i += 3
            if jenis in (1, 3, 4, 7):
                urut = (d[i + 3], int.from_bytes(d[i:i + 3], "little"))
                i += 4
            pecah = None
            if tanda & 0x10:
                pecah = struct.unpack(">IHI", d[i:i + 10])
                i += 10
            isi = d[i:i + panjang]
            i += panjang
            if nomor is not None:
                if nomor in self.sudah:
                    continue
                self.sudah.add(nomor)
            if pecah:
                jumlah, idp, ke = pecah
                bagian = self.pecahan.setdefault(idp, {})
                bagian[ke] = isi
                if len(bagian) < jumlah:
                    continue
                isi = b"".join(bagian[k] for k in range(jumlah))
                del self.pecahan[idp]
            if jenis in (3, 7) and urut:        # wajib diproses berurutan
                saluran, n = urut
                tahan = self.tertahan.setdefault(saluran, {})
                tahan[n] = isi
                g = self.giliran.get(saluran, 0)
                while g in tahan:
                    self.masuk.append(tahan.pop(g))
                    g += 1
                self.giliran[saluran] = g
            else:
                self.masuk.append(isi)


# ───────────────────────── bot ───────────────────────────────────────────────
# ── foto: gambar pandangan mata bot (dari data dunia, bukan tangkapan layar game) ──
FOTO_LEBAR, FOTO_TINGGI, FOTO_JAUH, FOTO_BESAR = 256, 144, 48, 3
WARNA_BLOK = {1: (128, 128, 128), 2: (95, 160, 55), 3: (134, 96, 67), 4: (115, 115, 115), 5: (178, 142, 88),
    7: (60, 60, 60), 8: (50, 90, 210), 9: (50, 90, 210), 10: (235, 110, 20), 11: (235, 110, 20),
    12: (220, 207, 150), 13: (135, 127, 122), 17: (102, 80, 50), 18: (50, 115, 35), 20: (190, 225, 240),
    24: (216, 203, 155), 41: (245, 210, 60), 42: (220, 220, 220), 43: (160, 160, 160), 44: (160, 160, 160),
    45: (150, 82, 66), 47: (150, 110, 65), 48: (95, 125, 95), 49: (30, 20, 45), 53: (178, 142, 88),
    54: (160, 115, 45), 58: (150, 105, 60), 61: (105, 105, 105), 64: (150, 115, 65), 67: (115, 115, 115),
    73: (140, 80, 80), 78: (240, 245, 250), 79: (160, 190, 250), 80: (240, 245, 250), 85: (170, 135, 85),
    89: (250, 215, 130), 98: (122, 122, 122), 102: (190, 225, 240), 108: (150, 82, 66), 109: (122, 122, 122),
    110: (125, 110, 130), 155: (235, 232, 224), 156: (235, 232, 224), 161: (50, 115, 35), 162: (70, 50, 30),
    172: (150, 92, 66), 243: (110, 80, 40)}
WARNA_CAT = [(233, 236, 236), (240, 118, 19), (189, 68, 179), (58, 175, 217), (248, 197, 39), (112, 185, 25),
    (237, 141, 172), (62, 68, 71), (142, 142, 134), (21, 137, 145), (121, 42, 172), (53, 57, 157),
    (114, 71, 40), (84, 109, 27), (161, 39, 34), (30, 30, 34)]
BLOK_CAT = {35, 159, 171, 236, 237}           # wool, terracotta, karpet, concrete: warna ikut data
# bentuk yang bukan kubus penuh: (x1, y1, z1, x2, y2, z2) di dalam petak, lalu warnanya
BENTUK = {6: ((.2, 0, .2, .8, .8, .8), (60, 130, 40)), 31: ((.2, 0, .2, .8, .6, .8), (90, 150, 55)),
    32: ((.2, 0, .2, .8, .6, .8), (130, 100, 50)), 37: ((.35, 0, .35, .65, .6, .65), (240, 220, 40)),
    38: ((.35, 0, .35, .65, .6, .65), (205, 35, 35)), 39: ((.3, 0, .3, .7, .4, .7), (150, 110, 80)),
    40: ((.3, 0, .3, .7, .4, .7), (190, 40, 40)), 50: ((.42, 0, .42, .58, .65, .58), (255, 200, 60)),
    59: ((.1, 0, .1, .9, .7, .9), (180, 170, 60)), 85: ((.35, 0, .35, .65, 1, .65), (170, 135, 85)),
    171: ((0, 0, 0, 1, .08, 1), None), 78: ((0, 0, 0, 1, .15, 1), (240, 245, 250))}
WARNA_MOB = {10: (240, 240, 235), 11: (80, 55, 40), 12: (235, 150, 150), 13: (225, 225, 225), 14: (170, 165, 160),
    15: (120, 90, 70), 16: (170, 40, 40), 23: (130, 100, 70), 24: (90, 90, 90), 32: (70, 130, 70),
    33: (90, 190, 80), 34: (190, 190, 190), 35: (50, 40, 40), 37: (110, 200, 110), 38: (25, 15, 35)}
NAMA_MOB = {10: "ayam", 11: "sapi", 12: "babi", 13: "domba", 14: "serigala", 16: "sapi jamur", 23: "kuda",
    24: "keledai", 32: "zombie", 33: "creeper", 34: "skeleton", 35: "laba-laba", 37: "slime", 38: "enderman"}


# wajah & rambut Steve, 8x8: R rambut, K kulit, P putih mata, M bola mata, H hidung, B mulut
WAJAH = ("RRRRRRRR", "RRRRRRRR", "RKKKKKKR", "KKKKKKKK", "KPMKKMPK", "KKKHHKKK", "KKBKKBKK", "KKBBBBKK")
WARNA_WAJAH = {"R": (50, 34, 14), "K": (170, 120, 92), "P": (240, 240, 240), "M": (65, 55, 140),
               "H": (115, 72, 55), "B": (70, 40, 30)}


def kulit_kepala(yaw):
    """Warna kepala pemain di titik yang kena sinar; wajah ada di sisi arah hadapnya."""
    arah = int(((yaw % 360) + 45) // 90) % 4                  # 0 +z, 1 -x, 2 -z, 3 +x
    sumbu_muka, tanda = ((2, 1), (0, -1), (2, -1), (0, 1))[arah]

    def warna(titik, sumbu, d, k):
        u = [min(7, max(0, int((titik[i] - k[i]) / (k[i + 3] - k[i]) * 8))) for i in range(3)]
        baris = 7 - u[1]
        if sumbu == 1:
            return WARNA_WAJAH["R" if d[1] < 0 else "K"]
        if sumbu == sumbu_muka:
            di_muka = (d[sumbu] < 0) == (tanda > 0)
            if di_muka:
                return WARNA_WAJAH[WAJAH[baris][u[2 - sumbu]]]
            return WARNA_WAJAH["R" if baris < 7 else "K"]     # belakang kepala
        ke_depan = u[sumbu_muka] if tanda > 0 else 7 - u[sumbu_muka]
        return WARNA_WAJAH["R" if baris < 2 or (ke_depan < 4 and baris < 6) else "K"]

    return warna


def kotak_benda(kaki, jenis, yaw=0.0):
    """Potongan badan (kotak 3D + warna) untuk pemain (jenis None) atau makhluk."""
    x, y, z = kaki
    def k(l, b, t, warna):
        return (x - l, y + b, z - l, x + l, y + t, z + l, warna)
    if jenis is None:
        return [k(.18, 0, .75, (40, 45, 120)), k(.27, .75, 1.4, (10, 130, 130)), k(.25, 1.4, 1.9, kulit_kepala(yaw))]
    warna = WARNA_MOB.get(jenis, (200, 80, 200))
    if jenis in (32, 34, 38):
        atas = 2.9 if jenis == 38 else 1.9
        return [k(.25, 0, atas - .5, tuple(c * 3 // 4 for c in warna)), k(.25, atas - .5, atas, warna)]
    if jenis == 33:
        return [k(.3, 0, 1.2, warna), k(.27, 1.2, 1.7, warna)]
    tinggi, lebar = {10: (.6, .22), 11: (1.3, .45), 12: (.9, .45), 13: (1.2, .45), 35: (.7, .65),
                     37: (1.0, .5), 23: (1.5, .5)}.get(jenis, (1.0, .4))
    return [k(lebar, 0, tinggi, warna)]


def tembak_kotak(o, d, k):
    """Sinar kena kotak? Hasil (jarak, sumbu sisi) atau None."""
    dekat, jauh, sumbu = 0.0, 1e9, 0
    for i in range(3):
        if d[i] == 0:
            if not k[i] <= o[i] <= k[i + 3]:
                return None
            continue
        a, b = (k[i] - o[i]) / d[i], (k[i + 3] - o[i]) / d[i]
        if a > b:
            a, b = b, a
        if a > dekat:
            dekat, sumbu = a, i
        jauh = min(jauh, b)
        if dekat > jauh:
            return None
    return dekat, sumbu


def tulis_png(berkas, lebar, tinggi, baris, besar):
    mentah = bytearray()
    for r in baris:
        lebar_r = bytearray()
        for i in range(0, len(r), 3):
            lebar_r += r[i:i + 3] * besar
        for _ in range(besar):
            mentah += b"\x00" + lebar_r
    def bagian(nama, isi):
        return struct.pack(">I", len(isi)) + nama + isi + struct.pack(">I", zlib.crc32(nama + isi))
    with open(berkas, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + bagian(b"IHDR", struct.pack(">IIBBBBB", lebar * besar, tinggi * besar,
                8, 2, 0, 0, 0)) + bagian(b"IDAT", zlib.compress(bytes(mentah), 6)) + bagian(b"IEND", b""))


def gambar_pandangan(mata, yaw, pitch, blok, warna_data, benda, jam, cuaca=0):
    """blok(x,y,z) -> id/None. benda = [(kaki, jenis[, yaw])]. cuaca 0 cerah, 1 hujan, 2 petir."""
    ya, pa = math.radians(yaw), math.radians(pitch)
    depan = (-math.sin(ya) * math.cos(pa), -math.sin(pa), math.cos(ya) * math.cos(pa))
    kanan = (-math.cos(ya), 0.0, -math.sin(ya))
    atas = (-math.sin(ya) * math.sin(pa), math.cos(pa), math.cos(ya) * math.sin(pa))
    skala = math.tan(math.radians(70) / 2)
    rasio = FOTO_LEBAR / FOTO_TINGGI
    terang = (0.45 if 13000 <= jam < 23000 else 1.0) * (1.0, 0.65, 0.45)[cuaca]
    langit_atas = (int(115 * terang * terang), int(165 * terang * terang), int(250 * terang))
    ufuk = (230 * terang,) * 3
    if cuaca:                                       # mendung: langit kelabu
        langit_atas = (int(150 * terang), int(154 * terang), int(160 * terang))
        ufuk = (190 * terang, 193 * terang, 198 * terang)
    kotak = [k for kaki, *ciri in benda if math.dist(mata, kaki) < FOTO_JAUH for k in kotak_benda(kaki, *ciri)]
    kotak = [k for k in kotak if not all(k[i] - .2 < mata[i] < k[i + 3] + .2 for i in (0, 2))
             or not k[1] - .5 < mata[1] < k[4] + .5]      # badan yang menimpa mata tidak digambar
    simpan = {}

    def isi_petak(x, y, z):
        kunci = (x, y, z)
        nomor = simpan.get(kunci, -1)
        if nomor == -1:
            nomor = simpan[kunci] = blok(x, y, z)
        return nomor

    baris = []
    for py in range(FOTO_TINGGI):
        v = (1 - 2 * (py + .5) / FOTO_TINGGI) * skala
        hasil = bytearray()
        for px in range(FOTO_LEBAR):
            u = (2 * (px + .5) / FOTO_LEBAR - 1) * skala * rasio
            d = [depan[i] + kanan[i] * u + atas[i] * v for i in range(3)]
            p = math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2])
            d = [c / p for c in d]
            batas, kena = FOTO_JAUH, None
            for k in kotak:
                h = tembak_kotak(mata, d, k)
                if h and h[0] < batas:
                    warna = k[6]
                    if callable(warna):
                        warna = warna([mata[i] + d[i] * h[0] for i in range(3)], h[1], d, k)
                    batas, kena = h[0], (warna, h[1])
            # telusuri petak demi petak (DDA)
            sel = [math.floor(c) for c in mata]
            langkah = [1 if c > 0 else -1 for c in d]
            delta = [abs(1 / c) if c else 1e9 for c in d]
            berikut = [((sel[i] + (d[i] > 0)) - mata[i]) / d[i] if d[i] else 1e9 for i in range(3)]
            saring, t, sumbu, lalu = 0, 0.0, 1, None
            while t < batas:
                nomor = isi_petak(*sel)
                if nomor:
                    if nomor in BENTUK:
                        bentuk, warna = BENTUK[nomor]
                        h = tembak_kotak(mata, d, tuple(sel[i % 3] + bentuk[i] for i in range(6)))
                        if h and h[0] < batas:
                            batas = h[0]
                            kena = (warna or WARNA_CAT[warna_data(*sel)], h[1])
                            break
                    elif nomor in (20, 102, 8, 9):            # tembus pandang
                        if nomor in (8, 9):
                            saring = 1
                        elif lalu != nomor:
                            titik = [(mata[i] + d[i] * t) % 1 for i in range(3) if i != sumbu]
                            if min(titik) < .07 or max(titik) > .93:
                                batas, kena = t, ((225, 240, 250), sumbu)
                                break
                            saring = 2
                    else:
                        warna = (WARNA_CAT[warna_data(*sel)] if nomor in BLOK_CAT
                                 else WARNA_BLOK.get(nomor, (170, 120, 170)))
                        titik = [mata[i] + d[i] * t for i in range(3)]
                        tx, ty = [int(titik[i] % 1 * 8) for i in range(3) if i != sumbu]
                        acak = ((tx * 7 + ty * 13 + sel[0] * 3 + sel[1] * 5 + sel[2] * 11) * 2654435761 >> 7) % 17
                        k = 0.9 + acak * 0.012
                        if nomor == 2 and not (sumbu == 1 and d[1] < 0):      # sisi rumput = tanah
                            if (titik[1] % 1) < .8:
                                warna = WARNA_BLOK[3]
                        elif nomor in (45, 98) and sumbu != 1:                # garis bata
                            baris_bata = int(titik[1] % 1 * 4)
                            if titik[1] * 4 % 1 < .15 or (titik[0 if sumbu == 2 else 2] * 2 + baris_bata * .5) % 1 < .08:
                                k = 1.25
                        elif nomor == 5 and ty % 3 == 0:
                            k *= .85
                        batas, kena = t, (tuple(min(255, int(c * k)) for c in warna), sumbu)
                        break
                lalu = nomor
                sumbu = 0 if berikut[0] < berikut[1] and berikut[0] < berikut[2] else 1 if berikut[1] < berikut[2] else 2
                t = berikut[sumbu]
                berikut[sumbu] += delta[sumbu]
                sel[sumbu] += langkah[sumbu]

            if kena:
                warna, sisi = kena
                cahaya = (.8, 1.0 if d[1] < 0 else .55, .65)[sisi] * terang
                kabut = max(0.0, batas / FOTO_JAUH - .55) / .45
                rgb = [warna[i] * cahaya * (1 - kabut) + langit_atas[i] * kabut for i in range(3)]
            else:
                pudar = max(0.0, 1 - max(d[1], 0) * 2.5) * .55
                rgb = [langit_atas[i] + (ufuk[i] - langit_atas[i]) * pudar for i in range(3)]
            if saring == 1:
                rgb = [rgb[0] * .45 + 20, rgb[1] * .55 + 40, rgb[2] * .5 + 110]
            elif saring == 2:
                rgb = [rgb[0] * .9 + 15, rgb[1] * .9 + 22, rgb[2] * .9 + 25]
            hasil += bytes(min(255, max(0, int(c))) for c in rgb)
        if FOTO_TINGGI // 2 - 3 <= py <= FOTO_TINGGI // 2 + 3:        # bidikan tengah
            tengah = FOTO_LEBAR // 2
            for px in (range(tengah - 3, tengah + 4) if py == FOTO_TINGGI // 2 else (tengah,)):
                hasil[px * 3:px * 3 + 3] = b"\xf0\xf0\xf0"
        baris.append(hasil)
    x, z = math.floor(mata[0]), math.floor(mata[2])
    if cuaca and not any(blok(x, y, z) for y in range(math.floor(mata[1]) + 1, math.floor(mata[1]) + 40)):
        acak = random.Random(7)                     # garis-garis air hujan (tidak digambar di bawah atap)
        for _ in range(260):
            px, py = acak.randrange(FOTO_LEBAR), acak.randrange(FOTO_TINGGI)
            for r in baris[py:py + acak.randrange(3, 10)]:
                for i, c in enumerate((90, 120, 215)):
                    r[px * 3 + i] = (r[px * 3 + i] + c) // 2
    return baris


# ── otak gerak: jaringan saraf hasil latihan PyTorch (otak/otak_latih.py), dijalankan Python biasa ──
ARAH_OTAK = ((1, 0), (-1, 0), (0, 1), (0, -1))


def baca_pth(berkas):
    """Bobot dari .pth (butuh PyTorch) sebagai daftar angka biasa."""
    import torch
    return {k: v.tolist() for k, v in torch.load(berkas, map_location="cpu", weights_only=True).items()}


# ── racik (crafting): resep asli, bahan diambil dari tas dengan /clear, hasil diberikan dengan /give ──
# nama: (ID hasil, nama di /give, jumlah jadi, {bahan: banyak}, perlu meja)
RESEP = {"papan": (5, "planks", 4, {"kayu": 1}, False), "stik": (280, "stick", 4, {"papan": 2}, False),
         "meja": (58, "crafting_table", 1, {"papan": 4}, False), "obor": (50, "torch", 4, {"arang": 1, "stik": 1}, False),
         "tungku": (61, "furnace", 1, {"cobble": 8}, True), "peti": (54, "chest", 1, {"papan": 8}, True),
         "pintu": (324, "wooden_door", 3, {"papan": 6}, True)}
for _alat, _ids, _nama, _bahan, _stik in (("kapak", (271, 275, 258), "axe", 3, 2), ("beliung", (270, 274, 257), "pickaxe", 3, 2),
                                         ("pedang", (268, 272, 267), "sword", 2, 1), ("sekop", (269, 273, 256), "shovel", 1, 2),
                                         ("cangkul", (290, 291, 292), "hoe", 2, 2)):
    for _i, (_akhiran, _awalan, _utama) in enumerate((("", "wooden_", "papan"), (" batu", "stone_", "cobble"),
                                                      (" besi", "iron_", "besi"))):
        RESEP[_alat + _akhiran] = (_ids[_i], _awalan + _nama, 1, {_utama: _bahan, "stik": _stik}, True)
NAMA_BAHAN = {"kayu": "kayu gelondongan", "papan": "papan", "stik": "stik", "cobble": "cobblestone",
              "arang": "batu bara/arang", "besi": "batang besi"}
# bahan -> {ID: nama di /clear}
BAHAN_ID = {"kayu": {17: "log", 162: "log2"}, "papan": {5: "planks"}, "stik": {280: "stick"},
            "cobble": {4: "cobblestone"}, "arang": {263: "coal"}, "besi": {265: "iron_ingot"}}


def rencana_racik(nama, punya, ada_meja):
    """punya: {bahan: banyak}. Hasil: (daftar resep berurutan, None) atau (None, bahan yang kurang)."""
    sisa, langkah, kurang = dict(punya), [], {}
    sisa["meja"] = sisa.get("meja", 0)

    def buat(n):
        _, _, jadi, bahan, perlu_meja = RESEP[n]
        if perlu_meja and not ada_meja and not sisa["meja"] and not any(x == "meja" for x in langkah):
            buat("meja")
        for b, banyak in bahan.items():
            while sisa.get(b, 0) < banyak:
                if b in ("papan", "stik"):
                    buat(b)
                else:
                    kurang[b] = kurang.get(b, 0) + banyak - sisa.get(b, 0)
                    sisa[b] = banyak
            sisa[b] -= banyak
        langkah.append(n)
        sisa[n] = sisa.get(n, 0) + jadi

    buat(nama)
    return (None, kurang) if kurang else (langkah, None)


# benda yang bisa disuruh taruh: (ID, nama di perintah, data blok)
BENDA = {"meja": (58, "crafting_table", 0), "tungku": (61, "furnace", 2), "peti": (54, "chest", 2),
         "obor": (50, "torch", 5)}


# ── otak kayu (RL, otak/otak_kayu_latih.py): 0-3 = melangkah ke ARAH_OTAK, 4 = tebang satu batang ──
def kayu_terjangkau(sel, kayu):
    """Batang yang bisa dipukul dari petak ini (terendah dulu), atau None."""
    x, y, z = sel
    dekat = [(ky - y, abs(kx - x) + abs(kz - z), (kx, ky, kz)) for kx, ky, kz in kayu
             if abs(kx - x) <= 1 and abs(kz - z) <= 1 and 0 <= ky - y <= 4]
    return min(dekat)[2] if dekat else None


def fitur_kayu(sel, kayu, langkah, berdiri):
    """Yang dilihat otak kayu. langkah(sel, a) -> petak tujuan / None; berdiri(x, y, z) -> bool."""
    x, y, z = sel
    ciri = []
    for a in range(4):
        n = langkah(sel, a)
        ciri += [1.0, (n[1] - y) / 3] if n else [0.0, 0.0]
    ciri.append(1.0 if kayu_terjangkau(sel, kayu) else 0.0)
    batang = {(kx, kz) for kx, ky, kz in kayu if 0 <= ky - y <= 4}      # hanya yang bisa dipukul
    for dx in range(-4, 5):
        for dz in range(-4, 5):
            tinggi = next((d for d in (0, 1, -1, -2) if berdiri(x + dx, y + d, z + dz)), None)
            ciri += [1.0 if (x + dx, z + dz) in batang else 0.0,
                     -1.0 if tinggi is None else tinggi / 3]
    guna = [k for k in kayu if 0 <= k[1] - y <= 4] or list(kayu)
    if guna:
        kx, ky, kz = min(guna, key=lambda k: (math.hypot(k[0] - x, k[2] - z), k[1]))
        jauh = math.hypot(kx - x, kz - z)
        ciri += [max(-1, min(1, (kx - x) / 8)), max(-1, min(1, (kz - z) / 8)), min(jauh, 24) / 24,
                 (kx - x) / max(jauh, 1), (kz - z) / max(jauh, 1)]
    else:
        ciri += [0.0] * 5
    return ciri


class Otak:
    def __init__(self, berkas):
        if berkas.endswith(".pth"):
            w = baca_pth(berkas)
            awalan = ("dek.0", "dek.2", "dek.4") if "dek.0.weight" in w else ("badan.0", "badan.2", "aksi")
            d = {"jendela": 5 if "otak_steve" in os.path.basename(berkas) else 0,
                 "lapis": [{"w": w[a + ".weight"], "b": w[a + ".bias"]} for a in awalan]}
        else:
            with open(berkas) as f:
                d = json.load(f)
        self.r, self.lapis = d["jendela"], d["lapis"]

    def skor(self, masuk):
        x = masuk
        for n, l in enumerate(self.lapis):
            x = [sum(map(operator.mul, baris, x)) + b for baris, b in zip(l["w"], l["b"])]
            if n < len(self.lapis) - 1:
                x = [v if v > 0 else 0.0 for v in x]
        return x

    @staticmethod
    def muat(nama="otak_steve.json"):
        for folder in (os.path.dirname(os.path.abspath(__file__)), os.path.expanduser("~"), "/sdcard/Download"):
            for berkas in (os.path.join(folder, nama[:-5] + ".pth"), os.path.join(folder, nama)):
                if os.path.exists(berkas):
                    try:
                        otak = Otak(berkas)
                        print("(Otak dipakai: %s)" % berkas, flush=True)
                        return otak
                    except Exception as e:
                        print("(%s gagal dibaca: %r)" % (berkas, e), flush=True)
        return None


# ── otak kreasi: model generatif (otak/otak_kreasi_latih.py) yang merancang bangunan ──
BAHAN_DINDING = [("planks", 0), ("planks", 1), ("planks", 2), ("stonebrick", 0), ("brick_block", 0),
                 ("cobblestone", 0), ("sandstone", 0), ("quartz_block", 0)] + [("wool", w) for w in (0, 1, 3, 4, 5, 6)]
BAHAN_ATAP = [("brick_block", 0), ("planks", 1), ("planks", 5), ("stonebrick", 0), ("cobblestone", 0),
              ("wool", 14), ("wool", 11), ("wool", 13), ("wool", 12), ("sandstone", 0)]
BAHAN_LANTAI = [("planks", 0), ("planks", 5), ("stonebrick", 0), ("cobblestone", 0), ("quartz_block", 0)]
BAHAN_TIANG = [("log", 0), ("log", 1), ("log", 2), ("quartz_block", 0), ("stonebrick", 0)]


def rancang_kreasi(otak, z=None):
    """Otak mengarang bangunan baru. Hasil: {(x, y, z): (blok, data)}, lebar 9, pintu di (4, 1..2, depan)."""
    z = z or [random.gauss(0, 1) for _ in range(12)]
    skor = otak.skor(z)
    bahan = [("air", 0), random.choice(BAHAN_DINDING), random.choice(BAHAN_ATAP), random.choice(BAHAN_LANTAI),
             ("glass", 0), random.choice(BAHAN_TIANG)]
    isi = {}
    for x in range(5):
        for y in range(8):
            for w in range(9):
                i = ((x * 8 + y) * 9 + w) * 6
                jenis = max(range(6), key=lambda j: skor[i + j])
                if jenis:
                    isi[(x, y, w)] = isi[(8 - x, y, w)] = jenis
    # buang blok yang melayang (tidak tersambung ke lantai)
    antre = [k for k in isi if k[1] == 0]
    nyambung = set(antre)
    while antre:
        x, y, w = antre.pop()
        for n in ((x + 1, y, w), (x - 1, y, w), (x, y + 1, w), (x, y - 1, w), (x, y, w + 1), (x, y, w - 1)):
            if n in isi and n not in nyambung:
                nyambung.add(n)
                antre.append(n)
    isi = {k: isi[k] for k in nyambung}
    if not isi:
        return {}
    depan = min(w for _, _, w in isi)
    for y in (1, 2):                                # pintu selalu ada
        isi.pop((4, y, depan), None)
        isi.pop((4, y, depan + 1), None)
    hasil = {k: bahan[j] for k, j in isi.items()}
    lantai = [w for _, y, w in isi if y == 0]
    if lantai:                                      # lampu di lantai tengah
        hasil[(4, 0, (min(lantai) + max(lantai)) // 2)] = ("glowstone", 0)
    return hasil


# ── otak tiru: jaringan berurutan (GRU) yang belajar dari rekamanmu (otak/otak_tiru_latih.py) ──
TIRU_AKSI = ("diam", "maju", "mundur", "kiri", "kanan", "tambang", "pasang", "pukul", "racik",
             "lompat", "lari", "pelan", "ganti", "pintu", "makan")
PINTU = {64, 193, 194, 195, 196, 197, 96, 107, 183, 184, 185, 186, 187}      # pintu, pintu jebakan, gerbang pagar
MAKANAN = {260, 282, 297, 319, 320, 322, 349, 350, 357, 360, 363, 364, 365, 366, 367, 391, 392, 393, 394, 396, 400,
           412, 424, 459, 463}
TIRU_BAHAN = (4, 5, 3, 13, 50)          # cobblestone, papan, tanah, kerikil, obor (+ "lainnya")
_BATU = {1, 7, 14, 15, 16, 21, 49, 56, 73, 74, 87, 129}
_TANAH = {2, 3, 12, 13, 60, 80, 82, 110, 198, 243}


def jenis_blok(n):
    """0 kosong, 1 tanah, 2 batu, 3 kayu, 4 daun, 5 cairan, 6 buatan."""
    if n is None or n in TEMBUS and n not in (8, 9):
        return 0
    return 1 if n in _TANAH else 2 if n in _BATU else 3 if n in (17, 162) else 4 if n in (18, 161) \
        else 5 if n in (8, 9, 10, 11) else 6


def kuadran(yaw):
    """Vektor petak (depan, kanan) untuk arah hadap yang dibulatkan ke 90 derajat."""
    depan = ((0, 1), (-1, 0), (0, -1), (1, 0))[int(((yaw % 360) + 45) // 90) % 4]
    return depan, (-depan[1], depan[0])


def kategori_barang(pegang):
    """0 kosong, 1 beliung, 2 kapak, 3 pedang, 4 batu, 5 kayu, 6 tanah, 7 obor, 8 lainnya."""
    return (0 if not pegang else 1 if pegang in (257, 270, 274, 278, 285) else
            2 if pegang in (258, 271, 275, 279, 286) else 3 if pegang in PEDANG else
            4 if pegang in (1, 4, 98) else 5 if pegang in (5, 17) else 6 if pegang in (2, 3) else
            7 if pegang == 50 else 8)


def fitur_tiru(blok, pegang, pitch, jam, hujan, mob, yaw, aksi_lalu, belok_lalu):
    """blok: 100 ID (5x4x5, urutan dx,dy,dz dari perekam). mob: [(dx,dy,dz,jenis)]. Diputar ikut arah hadap."""
    (fx, fz), (rx, rz) = kuadran(yaw)
    x = []
    for kanan in range(-2, 3):
        for dy in range(4):
            for maju in range(-2, 3):
                dx, dz = kanan * rx + maju * fx, kanan * rz + maju * fz
                j = jenis_blok(blok[((dx + 2) * 4 + dy) * 5 + dz + 2])
                x += [1.0 if j == k else 0.0 for k in range(1, 7)]
    barang = kategori_barang(pegang)
    x += [1.0 if barang == k else 0.0 for k in range(9)]
    sisa = ((yaw % 90) + 45) % 90 - 45
    fase = (jam or 0) / 24000 * 2 * math.pi
    x += [pitch / 90, sisa / 45, math.sin(fase), math.cos(fase), float(hujan)]
    musuh = [m for m in mob if m[3] in MONSTER and abs(m[1]) < 5]
    if musuh:
        m = min(musuh, key=lambda m: math.hypot(m[0], m[2]))
        jauh = math.hypot(m[0], m[2])
        x += [1.0, min(jauh, 16) / 16, (m[0] * fx + m[2] * fz) / max(jauh, 1), (m[0] * rx + m[2] * rz) / max(jauh, 1),
              float(m[3] == 33)]
    else:
        x += [0.0, 1.0, 0.0, 0.0, 0.0]
    aksi_lalu = 1 if aksi_lalu in (9, 10, 11) else aksi_lalu     # lompat/lari/pelan = sedang maju
    x += [1.0 if aksi_lalu == k else 0.0 for k in range(8)]
    x += [1.0 if belok_lalu == k else 0.0 for k in range(3)]
    return x


TUJUAN = ("tebang", "tambang", "bangun", "pulang", "lawan", "jelajah", "istirahat")


def ringkas_luas(luas, yaw):
    """luas: jenis blok 11x6x11 (dx, dy, dz). Hasil: isi 9 sektor di sekitar, diputar ikut arah hadap."""
    if luas is None:
        return [0.0] * 46
    (fx, fz), (rx, rz) = kuadran(yaw)
    hitung, banyak = [[0] * 5 for _ in range(9)], [0] * 9
    kolom = {1: 0, 2: 1, 3: 2, 4: 3, 6: 4}              # tanah, batu, kayu, daun, buatan
    for i, j in enumerate(luas):
        dx, sisa = divmod(i, 66)
        dz = sisa % 11 - 5
        dx -= 5
        maju, kanan = dx * fx + dz * fz, dx * rx + dz * rz
        sektor = (0 if maju < -1 else 1 if maju < 2 else 2) * 3 + (0 if kanan < -1 else 1 if kanan < 2 else 2)
        banyak[sektor] += 1
        if j in kolom:
            hitung[sektor][kolom[j]] += 1
    return [1.0] + [min(1.0, 3 * h / max(n, 1)) for baris, n in zip(hitung, banyak) for h in baris]


def fitur_tambahan(tujuan, p, yaw, rumah, luas):
    """Tambahan untuk otak bertujuan: tujuan, arah dan jarak rumah, pandangan luas."""
    x = [1.0 if tujuan == t else 0.0 for t in TUJUAN]
    if rumah:
        (fx, fz), (rx, rz) = kuadran(yaw)
        dx, dz = rumah[0] - p[0], rumah[1] - p[2]
        jauh = math.hypot(dx, dz)
        x += [1.0, min(jauh, 64) / 64, (dx * fx + dz * fz) / max(jauh, 1), (dx * rx + dz * rz) / max(jauh, 1)]
    else:
        x += [0.0, 0.0, 0.0, 0.0]
    return x + ringkas_luas(luas, yaw)


class OtakTiru:
    """GRU yang sama dengan torch.nn.GRU, dijalankan Python biasa."""
    def __init__(self, berkas):
        if berkas.endswith(".pth"):
            w = baca_pth(berkas)
            self.d = {"masuk": w["masuk.weight"], "masuk_b": w["masuk.bias"],
                      "gru_i": w["gru.weight_ih_l0"], "gru_ib": w["gru.bias_ih_l0"],
                      "gru_h": w["gru.weight_hh_l0"], "gru_hb": w["gru.bias_hh_l0"],
                      "kepala": {k: [w["kepala.%s.weight" % k], w["kepala.%s.bias" % k]]
                                 for k in ("aksi", "belok", "tinggi", "bahan")}}
        else:
            with open(berkas) as f:
                self.d = json.load(f)

    @staticmethod
    def kali(w, b, x):
        return [sum(map(operator.mul, baris, x)) + c for baris, c in zip(w, b)]

    def langkah(self, x, h):
        d, n = self.d, len(self.d["gru_h"][0])
        e = [v if v > 0 else 0.0 for v in self.kali(d["masuk"], d["masuk_b"], x)]
        a = self.kali(d["gru_i"], d["gru_ib"], e)
        r = [1 / (1 + math.exp(-a[i] - (sum(map(operator.mul, d["gru_h"][i], h)) + d["gru_hb"][i])))
             for i in range(n)]
        z = [1 / (1 + math.exp(-a[n + i] - (sum(map(operator.mul, d["gru_h"][n + i], h)) + d["gru_hb"][n + i])))
             for i in range(n)]
        baru = [math.tanh(a[2 * n + i] + r[i] * (sum(map(operator.mul, d["gru_h"][2 * n + i], h))
                                                 + d["gru_hb"][2 * n + i])) for i in range(n)]
        h = [(1 - z[i]) * baru[i] + z[i] * h[i] for i in range(n)]
        return {k: self.kali(w, b, h) for k, (w, b) in d["kepala"].items()}, h


class OtakTiruTorch:
    """Otak tiru besar (.pth), dijalankan langsung dengan PyTorch."""
    def __init__(self, berkas):
        import torch
        self.torch = torch
        torch.set_num_threads(1)
        w = torch.load(berkas, map_location="cpu", weights_only=True)
        self.lebar, isi = w["masuk.weight"].shape
        self.masuk = torch.nn.Linear(isi, self.lebar)
        self.gru = torch.nn.GRU(self.lebar, self.lebar)
        self.kepala = {k.split(".")[1]: torch.nn.Linear(self.lebar, v.shape[0])
                       for k, v in w.items() if k.startswith("kepala.") and k.endswith(".weight")}
        for nama, lapis in [("masuk", self.masuk), ("gru", self.gru)] + \
                [("kepala." + k, l) for k, l in self.kepala.items()]:
            lapis.load_state_dict({k[len(nama) + 1:]: v for k, v in w.items() if k.startswith(nama + ".")})

    def langkah(self, x, h):
        torch = self.torch
        with torch.no_grad():
            if not torch.is_tensor(h):
                h = torch.zeros(1, self.lebar)
            o, h = self.gru(torch.relu(self.masuk(torch.tensor([x], dtype=torch.float32))), h)
            return {k: l(o)[0].tolist() for k, l in self.kepala.items()}, h


class OtakTiruTransformer(OtakTiruTorch):
    """Otak tiru Transformer (.pth dari notebook Colab). h = cuplikan-cuplikan terakhir."""
    def __init__(self, berkas):
        import torch
        self.torch = torch
        torch.set_num_threads(1)
        w = torch.load(berkas, map_location="cpu", weights_only=True)
        self.panjang, d = w["posisi"].shape
        self.isi = w["masuk.weight"].shape[1]
        n = len({k.split(".")[2] for k in w if k.startswith("badan.layers.")})
        lapis = torch.nn.TransformerEncoderLayer(d, 4, d * 4, activation="gelu", batch_first=True, norm_first=True)
        self.jaringan = torch.nn.Module()
        self.jaringan.masuk = torch.nn.Linear(w["masuk.weight"].shape[1], d)
        self.jaringan.posisi = torch.nn.Parameter(torch.zeros(self.panjang, d))
        self.jaringan.badan = torch.nn.TransformerEncoder(lapis, n, torch.nn.LayerNorm(d), enable_nested_tensor=False)
        self.jaringan.kepala = torch.nn.ModuleDict(
            {k.split(".")[1]: torch.nn.Linear(d, v.shape[0])
             for k, v in w.items() if k.startswith("kepala.") and k.endswith(".weight")})
        self.jaringan.load_state_dict(w)
        self.jaringan.eval()

    def langkah(self, x, h):
        torch, j = self.torch, self.jaringan
        h = ((h or []) + [x])[-self.panjang:]
        with torch.no_grad():
            t = len(h)
            sebab = torch.triu(torch.ones(t, t, dtype=torch.bool), 1)
            o = j.badan(j.masuk(torch.tensor([h], dtype=torch.float32)) + j.posisi[:t], mask=sebab)[0, -1]
            return {k: l(o).tolist() for k, l in j.kepala.items()}, h


def muat_tiru():
    """Utamakan otak_tiru_besar.pth (butuh PyTorch), kalau tidak bisa pakai otak_tiru.json."""
    folder = (os.path.dirname(os.path.abspath(__file__)), os.path.expanduser("~"), "/sdcard/Download")
    for nama, kelas in (("otak_tiru_transformer.pth", OtakTiruTransformer), ("otak_tiru_besar.pth", OtakTiruTorch), ("otak_tiru.pth", OtakTiru),
                        ("otak_tiru.json", OtakTiru)):
        for f in folder:
            jalur = os.path.join(f, nama)
            if os.path.exists(jalur):
                try:
                    otak = kelas(jalur)
                    print("(Otak tiru dipakai: %s)" % jalur, flush=True)
                    return otak
                except Exception as e:
                    print("(%s gagal dibaca: %r)" % (nama, e), flush=True)
    return None


def undi(skor, suhu=0.8):
    atas = max(skor)
    bobot = [math.exp((v - atas) / suhu) for v in skor]
    return random.choices(range(len(skor)), bobot)[0]


# ── pelindung bangunan: petak yang tidak boleh ditambang bot ──
class Lindung:
    petak, area, dimuat = set(), [], False      # petak pasanganmu; area = (x, z, jari-jari)

    @classmethod
    def berkas(cls):
        return os.path.join(os.path.dirname(os.path.abspath(__file__)), "lindung.json")

    @classmethod
    def muat(cls):
        """Dari berkas simpanan, ditambah semua blok yang pernah kamu pasang di rekaman."""
        if cls.dimuat:
            return
        cls.dimuat = True
        try:
            with open(cls.berkas()) as f:
                d = json.load(f)
            cls.petak.update(map(tuple, d["petak"]))
            cls.area.extend(map(tuple, d["area"]))
        except (OSError, ValueError, KeyError):
            pass
        for folder in ("/sdcard/Download", os.path.expanduser("~")):
            try:
                nama = [n for n in os.listdir(folder) if n.startswith("rekaman_") and n.endswith(".jsonl")]
                for n in nama:
                    with open(os.path.join(folder, n)) as f:
                        for baris in f:
                            if baris.startswith('{"t":"pasang"'):
                                cls.petak.add(tuple(json.loads(baris)["di"]))
            except (OSError, ValueError, KeyError):
                pass

    @classmethod
    def simpan(cls):
        try:
            with open(cls.berkas(), "w") as f:
                json.dump({"petak": sorted(cls.petak), "area": cls.area}, f)
        except OSError as e:
            print("(Daftar lindung tidak tersimpan: %r)" % e, flush=True)

    @classmethod
    def kena(cls, x, y, z):
        """Termasuk petak di sebelahnya, supaya lantai dan penyangga ikut aman."""
        if any(math.hypot(x - a, z - b) <= r for a, b, r in cls.area):
            return True
        return any((x + i, y + j, z + k) in cls.petak for i in (-1, 0, 1) for j in (-1, 0, 1) for k in (-1, 0, 1))


class Bot:
    LAHAN = []                          # (x, z) lahan yang sudah dibangun, supaya tidak ditimpa
    INTAI = False                       # python file.py intai  -> langsung sembunyi & merekam
    SEMUA = []          # semua bot yang sedang jalan
    KALAH = {}          # pesan "sudah kalah" terakhir
    KLAIM = {}          # pohon yang sedang ditebang: (x, z) -> nama bot
    ISTANA_JADI = 0     # kapan istana terakhir selesai

    def __init__(self, host, port=19132, nama=NAMA):
        self.nama = nama
        self.wanita = nama == NAMA_WANITA
        self.jarak = 4.2 if self.wanita else 2.5        # jarak saat mengikuti
        self.sudah_pindah = Bot.ISTANA_JADI
        self.net = RakNet(host, port)
        self.priv = secrets.randbelow(N - 1) + 1
        self.pub = kunci_publik(self.priv)
        self.enkripsi = None            # (enkriptor, dekriptor)
        self.kunci = b""
        self.hitung_kirim = self.hitung_terima = 0
        self.murni = None
        self.eid = None
        self.kaki = [0.0, 0.0, 0.0]
        self.yaw = self.pitch = 0.0
        self.pemain = {}                # eid -> [nama, [x, y kaki, z]]
        self.meta = {}                  # data blok (warna) per potongan dunia
        self.meta_ubah = {}
        self.memotret = False
        self.otak, self.otak_aktif = None, False
        self.kegiatan, self.mandiri = None, False       # otak pemilih kegiatan
        self.mandiri_lupa()
        self.rekaman = None             # berkas data latihan (rekam nyala)
        self.rekam_n = {"jalan": 0, "pilih": 0, "ajar": 0, "contoh": 0}
        self.rekam_sel, self.rekam_ruas = None, 0
        self.pegangan = {}              # eid pemain -> ID barang yang dipegang
        self.minggir_rute, self.minggir_sampai, self.minggir_jeda = deque(), 0.0, 0.0
        self.susul_rute, self.habis_minggir = deque(), False
        self.sembunyi, self.intai_siap, self.intai_sejak = False, False, 0.0
        self.turun = False              # sedang turun dari persembunyian
        self.bebas, self.rumah = False, None            # mode hidup sendiri
        self.kreasi, self.karya = None, 0
        self.racik_antre, self.racik_cek, self.racik_waktu, self.racik_mati = None, None, 0.0, False
        self.rekam_tujuan, self.titik_rumah, self.tiru_tujuan_kegiatan = None, None, None
        self.otak_kayu = None
        self.waktu_bangun, self.waktu_putus = 0.0, 0.0
        self.bahaya, self.info_izin = 0, False
        self.rinci_lupa()
        self.tiru, self.meniru = muat_tiru(), False   # dimuat sebelum tersambung
        self.waktu_lindung = 0.0
        self.tiru_lupa()
        self.contoh_lupa()
        self.keputusan = deque(maxlen=2)        # pilihan mandiri terakhir, untuk dikoreksi
        self.paksa = (0, 0.0)                   # (pilihan yang kamu minta, berlaku sampai)
        self.otak_lupa()
        self.arah = {}                  # eid pemain -> yaw (arah wajah)
        self.pitch_bos = 0.0
        self.cuaca = [False, False]     # [hujan, petir]
        self.bos = None                 # eid pemain yang diikuti
        self.jejak = deque(maxlen=600)  # titik yang dilewati bos
        self.mode = "ikuti"
        self.siap = False
        self.mulai_game = 0
        self.lompat_mulai = 0
        self.terkirim, self.waktu_kirim = None, 0
        self.tanah = 0.0
        self.mob = {}                   # eid -> [jenis, x, y kaki, z]
        self.unik = {}                  # id unik -> eid
        self.tas = {}                   # slot -> (id, byte mentah)
        self.slot = 0                   # slot yang dipegang
        self.sasaran, self.waktu_kejar, self.waktu_pukul = None, 0, 0
        self.abaikan = {}               # eid -> sampai kapan tidak dikejar
        self.diingatkan, self.waktu_awas = set(), 0
        self.yaw_bos = 0.0
        self.pukulan = self.kena = 0
        self.waktu_tas = self.jawab_pedang = 0
        self.isi_tas_terakhir = None
        self.diserang = None
        self.barang_jatuh = {}          # eid -> [id, x, y, z]
        self.incar, self.waktu_incar = None, 0      # pedang yang sedang diambil
        self.waktu_mati = 0
        self.chunk = {}                 # (cx, cz) -> [id blok per sub-chunk]
        self.tugas, self.mode_lama, self.dt = None, "ikuti", 0.1
        self.gali = None                # posisi blok yang sedang dipukul
        self.kalah = Bot.KALAH
        self.presiden = False
        self.unik_saya = None
        self.jam = 0                    # waktu dunia
        self.gagal = 0                  # perintah yang ditolak game
        self.membangun = self.terbang = False
        self.istana = None              # (ox, y lantai, oz, fx, fz)
        self.mode_game = 0              # 0 survival, 1 kreatif
        self.kreatif = False            # sedang dikreatifkan sementara supaya aman terbang
        self.tinggal = False            # sedang tinggal di istana
        self.waktu_celoteh = 0
        self.operator = False           # boleh menjalankan perintah game
        self.antre_chat, self.waktu_chat = deque(), 0

    # ── kirim ──
    def kirim(self, pid, isi=b""):
        paket = uv(pid) + b"\x00\x00" + isi
        data = zlib.compress(uv(len(paket)) + paket, 7)
        if self.enkripsi:
            cek = hashlib.sha256(struct.pack("<Q", self.hitung_kirim) + data + self.kunci).digest()[:8]
            self.hitung_kirim += 1
            data = self.enkripsi[0](data + cek)
        self.net.kirim(b"\xfe" + data)

    def chat(self, pesan):
        print(f"<{self.nama}> {pesan}", flush=True)
        self.kirim(0x09, b"\x01\x00" + teks(self.nama) + teks(pesan) + teks(""))

    def login(self):
        kini = int(time.time())
        identitas = str(uuid.uuid3(uuid.NAMESPACE_DNS, self.nama.lower() + ".lokal"))
        rantai = jwt(self.priv, self.pub, {
            "nbf": kini - 3600, "iat": kini, "exp": kini + 86400, "iss": "self",
            "certificateAuthority": True, "identityPublicKey": self.pub,
            "extraData": {"displayName": self.nama, "identity": identitas}})
        klien = jwt(self.priv, self.pub, {
            "ClientRandomId": random.getrandbits(62),
            "ServerAddress": "%s:%d" % self.net.tujuan,
            "SkinId": "Standard_Custom",
            "SkinData": base64.b64encode(buat_skin(self.wanita)).decode(),
            "CapeData": "", "SkinGeometryName": "geometry.humanoid.custom", "SkinGeometry": "",
            "DeviceModel": "SteveAI", "DeviceOS": 1, "GameVersion": "1.2.0",
            "CurrentInputMode": 2, "DefaultInputMode": 2, "GuiScale": 0, "UIProfile": 0,
            "LanguageCode": "en_US"})
        a = json.dumps({"chain": [rantai]}, separators=(",", ":")).encode()
        b = klien.encode()
        isi = struct.pack("<I", len(a)) + a + struct.pack("<I", len(b)) + b
        self.kirim(0x01, struct.pack(">I", PROTOKOL) + teks(isi))

    def jabat_tangan(self, token):
        kepala, badan = token.split(".")[:2]
        server = b64dek(json.loads(b64dek(kepala))["x5u"])
        garam = b64dek(json.loads(b64dek(badan))["salt"])
        titik = (int.from_bytes(server[-96:-48], "big"), int.from_bytes(server[-48:], "big"))
        rahasia = kali(self.priv, titik)[0].to_bytes(48, "big")
        self.kunci = hashlib.sha256(garam + rahasia).digest()
        enk, _ = buat_cfb8(self.kunci, self.kunci[:16], True)
        dek, self.murni = buat_cfb8(self.kunci, self.kunci[:16], False)
        self.enkripsi = (enk, dek)
        print("Sambungan terenkripsi" + (" (AES bawaan, agak lambat di awal)." if self.murni else "."), flush=True)
        self.kirim(0x04)

    # ── terima ──
    def buka_batch(self, data):
        if self.enkripsi:
            ke = self.hitung_terima
            self.hitung_terima += 1
            awal = b""
            if self.murni and len(data) > 1500:
                # intip awalnya; data dunia (chunk) tidak diperlukan, lewati saja
                awal = self.enkripsi[1](data[:200])
                try:
                    r = Baca(zlib.decompressobj().decompress(awal, 16))
                    r.uv()
                    if r.uv() == 0x3A:
                        self.murni.lewati(data[200:])
                        return b""
                except (zlib.error, ValueError):
                    pass
            data = awal + self.enkripsi[1](data[len(awal):])
            data, cek = data[:-8], data[-8:]
            if hashlib.sha256(struct.pack("<Q", ke) + data + self.kunci).digest()[:8] != cek:
                raise ConnectionError("enkripsi tidak cocok (checksum salah)")
        return zlib.decompressobj().decompress(data, 1 << 24)

    def proses(self, isi):
        if not isi:
            return
        pid = isi[0]
        if pid == 0x00 and len(isi) >= 9:
            self.net.kirim(b"\x03" + isi[1:9] + struct.pack(">Q", int(time.time() * 1000)))
        elif pid == 0x10:
            self.net.kirim(b"\x13" + alamat(*self.net.tujuan) + alamat("127.0.0.1", 0) * 20
                           + struct.pack(">QQ", 0, int(time.time() * 1000)))
            print("Tersambung. Mengirim login...", flush=True)
            self.login()
        elif pid == 0x15:
            raise ConnectionError("game memutus sambungan")
        elif pid == 0xFE:
            r = Baca(self.buka_batch(isi[1:]))
            while r.i < len(r.d):
                p = Baca(r.ambil(r.uv()))
                jenis = p.uv()
                p.ambil(2)
                try:
                    self.paket(jenis, p)
                except (ValueError, KeyError, IndexError, struct.error) as e:
                    print(f"(paket 0x{jenis:02x} tidak terbaca: {e})", flush=True)

    def paket(self, pid, p):
        if pid == 0x03:
            self.jabat_tangan(p.teks())
        elif pid == 0x02:
            status = struct.unpack(">i", p.ambil(4))[0]
            if status == 0:
                print("Login diterima.", flush=True)
            elif status == 3:
                self.masuk_dunia()
            else:
                raise ConnectionError(f"login ditolak (status {status}), cek versi game 1.2.0")
        elif pid == 0x05:
            alasan = "" if p.byte() else p.teks()
            raise ConnectionError("dikeluarkan game: " + (alasan or "tanpa alasan"))
        elif pid == 0x06:
            self.kirim(0x08, b"\x03\x00\x00")
        elif pid == 0x07:
            self.kirim(0x08, b"\x04\x00\x00")
        elif pid == 0x0B:
            self.unik_saya = p.zz()
            self.eid = p.uv()
            gm = p.zz()
            x, y, z = p.vec()
            p.f(); p.f(); p.zz(); p.zz(); p.zz()
            gm_dunia = p.zz()
            self.mode_game = gm if gm in (0, 1, 2) else gm_dunia
            self.kaki = [x, y - MATA, z]
            self.tanah = self.kaki[1]
            self.mulai_game = time.time()
            self.kirim(0x45, zz(3))
            print("Masuk dunia, menunggu muncul...", flush=True)
        elif pid == 0x37:           # izin pemain
            p.uv()
            perintah = p.uv()
            p.uv()
            tingkat = p.uv()
            p.uv()
            if struct.unpack("<q", p.ambil(8))[0] == self.unik_saya:
                baru = perintah >= 1 or tingkat == 2
                if baru != self.operator:
                    self.operator = baru
                    print("(Izin operator: " + ("ya)" if baru else "tidak)"), flush=True)
                    if baru and self.presiden:
                        self.chat("Kuasa penuh sudah di tangan Presiden! Ketik kuasa.")
        elif pid == 0x4F:           # hasil perintah
            p.uv(); p.teks(); p.byte()
            if not p.uv():
                self.gagal += 1
                if self.membangun:
                    return
                print("(Game menolak perintah. Cek Activate Cheats dan izin Operator.)", flush=True)
        elif pid == 0x0A:           # waktu dunia
            self.jam = p.zz() % 24000
        elif pid == 0x3A:           # potongan dunia
            cx, cz = p.zz(), p.zz()
            data = Baca(p.ambil(p.uv()))
            sub, meta = [], []
            for _ in range(data.byte()):
                data.byte()
                sub.append(bytearray(data.ambil(4096)))
                meta.append(data.ambil(2048))
            self.chunk[(cx, cz)] = sub
            self.meta[(cx, cz)] = meta
            for k in [k for k in self.meta_ubah if (k[0] >> 4, k[2] >> 4) == (cx, cz)]:
                del self.meta_ubah[k]
        elif pid == 0x15:           # satu blok berubah
            x, y, z = p.zz(), p.uv(), p.zz()
            baru = p.uv()
            if (self.rekaman and not self.wanita and not baru and self.blok(x, y, z) in KAYU
                    and self.bos in self.pemain and math.dist((x, y, z), self.pemain[self.bos][1]) < 7
                    and not any(b.tugas for b in Bot.SEMUA)):      # bukan bot yang menebang
                self.kamu_tebang = time.time()
                self.kamu_kayu += 1
                self.contoh_catat(3, 1.5)
            data = p.uv() & 15
            if (not self.wanita and baru not in (0, 8, 9, 10, 11) and self.blok(x, y, z) in (0, 8, 9, 31, 78, 175)
                    and not any(b.tugas or b.membangun for b in Bot.SEMUA)
                    and any(math.dist((x, y, z), pos) < 7.5 for n, pos in list(self.pemain.values())
                            if n not in NAMA_BOT)):
                Lindung.muat()
                Lindung.petak.add((x, y, z))
                if time.time() - self.waktu_lindung > 5:
                    self.waktu_lindung = time.time()
                    Lindung.simpan()
            if self.rekaman and not self.wanita:
                self.rinci_blok(x, y, z, self.blok(x, y, z), baru, data)
            self.ubah_blok(x, y, z, baru)
            self.meta_ubah[(x, y, z)] = data
        elif pid == 0x0C:
            p.ambil(16)
            nama = p.teks()
            unik = p.zz()
            eid = p.uv()
            self.unik[unik] = eid
            pos = p.vec()
            self.pemain[eid] = [nama, pos]
            p.vec()                                 # kecepatan
            p.f()                                   # pitch
            self.arah[eid] = p.f()
            try:
                self.pegangan[eid] = p.barang()[0]
            except (ValueError, IndexError):
                pass
            if self.bos is None and nama not in NAMA_BOT:
                self.pilih_bos(eid)
        elif pid == 0x1F:           # pemain ganti barang di tangan
            eid = p.uv()
            self.pegangan[eid] = p.barang()[0]
            if eid == self.bos:
                self.rinci_n["ganti"] += 1
        elif pid == 0x2C:           # ayunan tangan: kalau kamu memukul di dekat monster = melawan
            aksi, eid = p.zz(), p.uv()
            if aksi == 1 and eid == self.bos:
                self.ayun_waktu = time.time()
                self.ayun_n += 1
                self.rinci_n["ayun"] += 1
            if aksi == 1 and eid == self.bos and self.rekaman and not self.wanita and eid in self.pemain:
                bos = self.pemain[eid][1]
                if any(j in MONSTER and math.dist((x, y, z), bos) < 5 for j, x, y, z in self.mob.values()):
                    self.kamu_pukul = time.time()
                    self.contoh_catat(1, 1.5)
        elif pid == 0x19:           # kejadian dunia, termasuk cuaca
            kode = p.zz()
            if 3001 <= kode <= 3004:        # mulai hujan, mulai petir, stop hujan, stop petir
                self.cuaca[(kode - 3001) % 2] = kode < 3003
        elif pid == 0x0D:           # makhluk muncul
            unik = p.zz()
            eid = p.uv()
            jenis = p.uv() & 0xFF       # game 1.2 menambah kode golongan di atas ID
            self.unik[unik] = eid
            self.mob[eid] = [jenis] + p.vec()
        elif pid == 0x0F:           # barang tergeletak
            unik = p.zz()
            eid = p.uv()
            nomor, _ = p.barang()
            self.unik[unik] = eid
            self.barang_jatuh[eid] = [nomor] + p.vec()
        elif pid == 0x0E:
            unik = p.zz()
            eid = self.unik.pop(unik, unik)
            self.hilang(eid)
            if self.pemain.pop(eid, None) and eid == self.bos:
                self.bos = None
                self.jejak.clear()
        elif pid == 0x1B:           # kejadian: 2 = terluka, 3 = mati
            eid = p.uv()
            kejadian = p.byte()
            if eid == self.bos and kejadian == 2:
                self.kamu_luka.append(time.time())
            if (eid == self.bos and kejadian in (9, 57) and self.rekaman and not self.wanita
                    and self.pegangan.get(eid) in MAKANAN and time.time() - self.waktu_makan > 2):
                self.waktu_makan = time.time()
                self.rinci_tulis({"t": "makan"})
            if eid == self.eid and kejadian == 2:
                self.waktu_luka.append(time.time())
            if eid == self.sasaran and kejadian == 2:
                if not self.kena:
                    print("(Pukulan kena!)", flush=True)
                self.kena += 1
            elif kejadian == 3 and eid in self.mob:
                if eid == self.sasaran:
                    nama = MONSTER.get(self.mob[eid][0], "monster").capitalize()
                    if time.time() - self.kalah.get(nama, 0) > 20:     # slime pecah banyak
                        self.kalah[nama] = time.time()
                        self.chat(nama + " sudah kalah.")
                self.hilang(eid)
        elif pid in (0x13, 0x12):       # pemain atau makhluk bergerak
            eid = p.uv()
            x, y, z = p.vec()
            if eid in self.mob:
                self.mob[eid][1:] = [x, y, z]
                return
            if eid in self.barang_jatuh:
                self.barang_jatuh[eid][1:] = [x, y, z]
                return
            pos = [x, y - MATA, z]
            if eid == self.eid:         # game membetulkan posisi bot
                self.kaki, self.terkirim = pos, None
                self.tanah = pos[1]
                self.jejak.clear()
                self.otak_lupa()
                self.kirim_posisi()     # akui dulu posisi itu sebelum melangkah lagi
                return
            if pid == 0x13 and eid not in self.pemain:     # MovePlayer = pasti pemain
                self.pemain[eid] = ["?", pos]
                if self.bos is None:
                    self.pilih_bos(eid)
            if eid in self.pemain:
                self.pemain[eid][1] = pos
                if pid == 0x13:
                    pitch = p.f()
                    self.arah[eid] = p.f()
                    if eid == self.bos:
                        self.pitch_bos = pitch
                    if eid == self.bos:
                        self.yaw_bos = self.arah[eid]
                if eid == self.bos:
                    self.catat_jejak(pos)
                    if self.rekaman:
                        self.rekam_langkah(pos)
        elif pid == 0x11:           # ada barang yang dipungut
            barang, pemungut = p.uv(), p.uv()
            self.barang_jatuh.pop(barang, None)
            if self.eid in (barang, pemungut):
                print("(Bot memungut barang.)", flush=True)
                self.minta_tas()
        elif pid == 0x30:           # slot yang menurut game sedang dipegang
            if p.uv() != self.slot:
                self.pegang()
        elif pid == 0x31:           # isi tas
            if p.uv() == 0:
                for slot in range(p.uv()):
                    self.isi_slot(slot, *p.barang())
                isi = " ".join(f"[{s}]={n}" for s, (n, _) in sorted(self.tas.items()) if n)
                if isi != self.isi_tas_terakhir:
                    self.isi_tas_terakhir = isi
                    print("(Isi tas bot: " + (isi or "kosong") + ")", flush=True)
        elif pid == 0x32:           # satu slot tas berubah
            if p.uv() == 0:
                self.isi_slot(p.uv(), *p.barang())
        elif pid == 0x09:
            jenis = p.byte()
            p.byte()
            if jenis in (1, 7):
                self.dengar(p.teks(), p.teks())
            elif jenis in (0, 5, 6):
                s = p.teks()
                if s.startswith("<") and "> " in s:
                    self.dengar(*s[1:].split("> ", 1))
        elif pid == 0x2A:
            if p.zz() <= 0:
                self.hidup_lagi()
        elif pid == 0x1D:
            if p.uv() == self.eid:
                for _ in range(p.uv()):
                    p.f(); p.f()
                    nilai = p.f()
                    p.f()
                    if p.teks() == "minecraft:health" and nilai <= 0:
                        self.hidup_lagi()
        elif pid == 0x2D:
            x, y, z = p.vec()
            self.kaki, self.terkirim = [x, y - MATA, z], None
            self.tanah = self.kaki[1]
            self.jejak.clear()
            self.minta_tas()

    def masuk_dunia(self):
        if not self.siap:
            self.siap = True
            print(self.nama + " sudah muncul di dunia.", flush=True)
            self.chat("Halo, saya Ibu Negara. Panggil saya: wanita bantuan." if self.wanita
                      else "Halo! Ketik bantuan untuk lihat perintah.")

    def hilang(self, eid):
        self.mob.pop(eid, None)
        self.barang_jatuh.pop(eid, None)
        self.abaikan.pop(eid, None)
        self.diingatkan.discard(eid)

    # ── pedang & jaga ──
    def isi_slot(self, slot, nomor, mentah):
        lama = self.tas.get(slot, (0, UDARA))[0]
        self.tas[slot] = (nomor, mentah)
        terbaik = max((s for s in self.tas if s < 9 and self.tas[s][0] in PEDANG),
                      key=lambda s: PEDANG[self.tas[s][0]][1], default=None)
        if terbaik is None or self.tugas:
            return
        if terbaik != self.slot or (slot == terbaik and nomor != lama):
            self.slot = terbaik
            self.pegang()
            self.chat("Saya pakai pedang " + PEDANG[self.tas[terbaik][0]][0] + ".")

    def minta_tas(self):
        """Transaksi 'tidak cocok': game membalas dengan seluruh isi tas."""
        self.waktu_tas = time.time()
        self.kirim(0x1E, uv(1) + uv(0))

    def jumlah(self, ids):
        total = 0
        for nomor, mentah in self.tas.values():
            if nomor in ids:
                r = Baca(mentah)
                r.zz()
                total += r.zz() & 0xFF
        return total

    def pegang(self):
        mentah = self.tas.get(self.slot, (0, UDARA))[1]
        self.kirim(0x1F, uv(self.eid) + mentah + bytes([self.slot, self.slot, 0]))

    def pukul(self, eid):
        x, y, z = self.kaki
        sasaran = self.mob[eid]
        mentah = self.tas.get(self.slot, (0, UDARA))[1]
        self.kirim(0x2C, zz(1) + uv(self.eid))                 # ayun tangan
        self.kirim(0x1E, uv(3) + uv(0) + uv(eid) + uv(1) + zz(self.slot) + mentah
                   + vec(x, y + MATA, z) + vec(sasaran[1], sasaran[2] + 0.8, sasaran[3]))
        self.pukulan += 1
        if self.diserang != eid:
            self.diserang = eid
            print(f"(Menyerang {MONSTER.get(sasaran[0], 'monster')}.)", flush=True)
        if self.pukulan % 8 == 0 and not self.kena:
            print(f"({self.pukulan} pukulan, belum ada yang kena. Pegang slot {self.slot}, "
                  f"barang {self.tas.get(self.slot, (0,))[0]}.)", flush=True)
        self.minta_tas()        # pedang berkurang daya tahannya, samakan lagi

    def hidup_lagi(self):
        if time.time() - self.waktu_mati > 3:
            self.waktu_mati = time.time()
            tinggal = self.tinggal
            self.batal()
            self.sasaran = self.incar = None
            print(f"({self.nama} mati, hidup lagi. Barangnya jatuh di tempat dia mati.)", flush=True)
            self.tas, self.slot, self.isi_tas_terakhir = {}, 0, None
            if tinggal:
                self.mulai_tugas(self.pulang(tunggu=20))
        self.kirim(0x24, uv(self.eid) + zz(7) + zz(0) + uv(0) + zz(0) + zz(0))

    def pilih_bos(self, eid):
        self.bos = eid
        self.jejak.clear()
        self.catat_jejak(self.pemain[eid][1])
        print("Mengikuti", self.pemain[eid][0], flush=True)

    def catat_jejak(self, pos):
        if not self.jejak or math.dist(self.jejak[-1], pos) > 0.35:
            self.jejak.append(list(pos))

    # ── presiden ──
    def perintah_game(self, perintah, diam=False):
        if not diam:
            print("(Perintah: /" + perintah + ")", flush=True)
        self.kirim(0x4D, teks("/" + perintah) + uv(0) + teks("") + b"\x00")

    def urusan_presiden(self, k, siapa):
        """Perintah mode presiden. True = sudah ditangani."""
        if self.wanita:
            if k in ("hormat", "salam"):
                self.lompat_mulai, self.tanah = time.time(), self.kaki[1]
                self.chat("Salam hormat.")
                return True
            if k in ("jadi presiden", "presiden") or k in KUASA and k != "senjata":
                self.chat("Itu wewenang Presiden. Ketik tanpa kata wanita.")
                return True
            return False
        if k in ("jadi presiden", "presiden", "angkat jadi presiden"):
            self.presiden = True
            self.lompat_mulai, self.tanah = time.time(), self.kaki[1]
            self.chat("Saya, SteveAI, resmi menjadi Presiden!")
            self.antre_chat.append("Ketik kuasa untuk melihat wewenang saya." if self.operator else
                                   "Kuasa saya belum ada. Jadikan saya Operator di daftar pemain.")
        elif not self.presiden:
            return False
        elif k in ("turun jabatan", "berhenti jadi presiden", "lengser"):
            self.presiden = False
            self.chat("Saya mengundurkan diri. Kembali jadi rakyat biasa.")
        elif k == "kuasa":
            self.chat("Kuasa: siang, malam, cerah, hujan, bansos, senjata, usir monster.")
            self.antre_chat.append("Juga: bangun istana, pulang, pidato, hormat, turun jabatan.")
        elif k == "pidato":
            self.chat(random.choice(PIDATO))
        elif k in ("hormat", "salam"):
            self.lompat_mulai, self.tanah = time.time(), self.kaki[1]
            self.pitch = 30.0
            self.chat("Hormat grak!")
        elif k in KUASA:
            if not self.operator:
                self.chat("Saya belum punya kuasa. Jadikan saya Operator dulu.")
                return True
            perintah, ucapan = KUASA[k]
            nama = siapa.replace('"', "")
            self.chat(ucapan.format(p=nama))
            for satu in perintah:
                self.perintah_game(satu.format(p=nama))
        else:
            return False
        return True

    # ── istana ──
    def titik(self, u, t, v):
        """Koordinat blok dari posisi lokal istana."""
        ox, oy, oz, fx, fz = self.istana
        return (ox - fz * u + fx * v, oy + t, oz + fx * u + fz * v)

    def rancang(self):
        """Tentukan lahan di depan pemain. Hasil: None, atau alasan tidak bisa."""
        if self.bos not in self.pemain:
            return "Saya belum melihat kamu. Coba jalan sedikit."
        x, y, z = self.pemain[self.bos][1]
        fx, fz = ((0, 1), (-1, 0), (0, -1), (1, 0))[round(self.yaw_bos / 90) % 4]
        oy = math.floor(y + 0.2) - 1
        # jalan masuk mulai 3 blok di depan pemain, pintu sejajar dengan pemain
        self.istana = (math.floor(x) + fx * 10 + fz * 9, oy, math.floor(z) + fz * 10 - fx * 9, fx, fz)
        for u in range(-2, 21):
            for v in range(-7, 15):
                for t in range(-1, 13):
                    nomor = self.blok(*self.titik(u, t, v))
                    if nomor is None:
                        return "Lahan di depan belum kelihatan. Maju sedikit lalu coba lagi."
                    if nomor not in ALAMI:
                        print("(Ada blok buatan di lahan: id %d di %s)" % (nomor, self.titik(u, t, v)), flush=True)
                        return "Di depanmu ada bangunan. Saya tidak mau merusaknya, cari lahan kosong."
        return None

    def jalur_bebas(self, a, b):
        n = int(math.dist(a, b) * 4) + 1
        for i in range(n + 1):
            x, y, z = (p + (q - p) * i / n for p, q in zip(a, b))
            sel = (math.floor(x), math.floor(y + 0.2), math.floor(z))
            if self.blok(*sel) not in TEMBUS or self.blok(sel[0], sel[1] + 1, sel[2]) not in TEMBUS:
                return False
        return True

    def melayang(self, tujuan):
        """Terbang ke tujuan; kalau terhalang, naik dulu ke atas atap."""
        rute = [tujuan]
        if not self.jalur_bebas(self.kaki, tujuan):
            atas = self.istana[1] + 12
            rute = [(self.kaki[0], atas, self.kaki[2]), (tujuan[0], atas, tujuan[2]), tujuan]
        for tuju in rute:
            while math.dist(self.kaki, tuju) > 0.05:
                jarak = math.dist(self.kaki, tuju)
                self.hadap(tuju[0] - self.kaki[0], 0, tuju[2] - self.kaki[2])
                f = min(1.0, 11 * self.dt / jarak)
                self.kaki = [a + (b - a) * f for a, b in zip(self.kaki, tuju)]
                yield

    def tempat_pasang(self, k):
        """Tempat melayang di dekat kotak yang akan dipasang."""
        u1, t1, v1, u2, t2, v2 = k[:6]
        u, v = (u1 + u2) // 2, (v1 + v2) // 2
        calon = [(u, t2 + 1, v), (u, t2 + 2, v)]
        for j in (2, 3, 4):
            calon += [(u, t2, v1 - j), (u1 - j, t2, v), (u2 + j, t2, v), (u, t2, v2 + j)]
        for c in calon:
            x, y, z = self.titik(*c)
            if self.blok(x, y, z) in TEMBUS and self.blok(x, y + 1, z) in TEMBUS:
                return (x + 0.5, y, z + 0.5)
        x, y, z = self.titik(u, 12, v)
        return (x + 0.5, y, z + 0.5)

    def aman_terbang(self, nyala):
        """Di dunia survival, Operator membuat dirinya kreatif selama terbang."""
        if nyala and self.operator and self.mode_game != 1 and not self.kreatif:
            self.kreatif = True
            self.perintah_game('gamemode creative "%s"' % self.nama)
        elif not nyala and self.kreatif:
            self.kreatif = False
            self.perintah_game('gamemode %s "%s"' % (("survival", "creative", "adventure")[self.mode_game], self.nama))

    def bangun_istana(self):
        denah = denah_istana()
        self.chat("Atas perintah Presiden, istana negara mulai dibangun!")
        self.membangun = self.terbang = True
        self.aman_terbang(True)
        for _ in range(8):
            yield
        self.perintah_game("gamerule sendcommandfeedback false")
        try:
            kabar, dicek = 25, False
            for i, k in enumerate(denah):
                u1, t1, v1, u2, t2, v2, nama, data = k
                if nama != "air" or t1 < 7:
                    yield from self.melayang(self.tempat_pasang(k))
                a, b = self.titik(u1, t1, v1), self.titik(u2, t2, v2)
                self.hadap((a[0] + b[0]) / 2 + 0.5 - self.kaki[0], (a[1] + b[1]) / 2 - self.kaki[1] - MATA,
                           (a[2] + b[2]) / 2 + 0.5 - self.kaki[2])
                self.kirim(0x2C, zz(1) + uv(self.eid))          # ayunkan tangan
                gagal = self.gagal
                self.perintah_game("fill %d %d %d %d %d %d %s %d" % (*a, *b, nama, data), diam=True)
                for x in range(min(a[0], b[0]), max(a[0], b[0]) + 1):
                    for y in range(a[1], b[1] + 1):
                        for z in range(min(a[2], b[2]), max(a[2], b[2]) + 1):
                            for bot in Bot.SEMUA or [self]:     # peta bot satunya ikut diperbarui
                                bot.ubah_blok(x, y, z, NOMOR_BLOK[nama])
                for _ in range(3):
                    yield
                if nama == "quartz_block" and not dicek:       # lantai pertama pasti mengubah sesuatu
                    dicek = True
                    for _ in range(10):
                        yield
                    if self.gagal > gagal:
                        self.chat("Game menolak perintah bangun. Cek Activate Cheats dan Operator.")
                        self.istana = None
                        self.aman_terbang(False)
                        return
                if i * 100 // len(denah) >= kabar:
                    self.chat("Istana sudah %d persen." % kabar)
                    kabar += 25
            self.simpan_istana()
            self.chat("Istana negara selesai! Presiden akan tinggal di sini.")
            Bot.ISTANA_JADI = time.time()
        finally:
            self.membangun = False
            self.perintah_game("gamerule sendcommandfeedback true")
        yield from self.ke_istana()
        yield from self.hidup()

    def simpan_istana(self):
        try:
            with open(BERKAS_ISTANA, "w") as f:
                json.dump(self.istana, f)
        except OSError as e:
            print("(Lokasi istana tidak bisa disimpan: %s)" % e, flush=True)

    def muat_istana(self):
        try:
            with open(BERKAS_ISTANA) as f:
                d = [int(n) for n in json.load(f)]
            return tuple(d) if len(d) == 5 else None
        except (OSError, ValueError, TypeError):
            return None

    def ke_istana(self):
        """Terbang / pindah ke halaman istana lalu turun di depan teras."""
        self.terbang = True
        self.aman_terbang(True)
        for _ in range(8):
            yield
        x, y, z = self.titik(9, 1, -5)
        tuju = (x + 0.5, y, z + 0.5)
        if math.dist(self.kaki, tuju) > 40:                 # terlalu jauh: langsung pindah
            self.kaki = list(tuju)
            for _ in range(60):                             # tunggu peta dikirim
                if self.blok(x, y - 1, z) is not None:
                    break
                yield
        else:
            yield from self.melayang(tuju)
        self.terbang = False
        self.tanah = self.kaki[1]
        for _ in range(10):                                 # mendarat dulu baru survival lagi
            yield
        self.aman_terbang(False)

    def pulang(self, tunggu=0):
        self.tinggal = True
        for _ in range(tunggu):
            yield
        yield from self.ke_istana()
        tahta = self.blok(*self.titik(TAHTA[0], TAHTA[1] - 1, TAHTA[2]))
        if tahta != 41:
            self.chat("Istananya tidak ada di sini. Ketik bangun istana.")
            self.istana = None
            return
        self.chat("Ibu Negara sudah di istana." if self.wanita else "Presiden sudah pulang ke istana.")
        yield from self.hidup()

    def jalan_ke(self, u, t, v):
        x, y, z = self.titik(u, t, v)
        jalur = self.cari_jalan({(x, y, z)})
        if jalur is None:                                   # buntu / di luar peta: pindah
            self.kaki = [x + 0.5, float(y), z + 0.5]
            yield
        else:
            yield from self.susuri(jalur)

    def hidup(self):
        """Kehidupan presiden di istana, sampai dipanggil pemain."""
        self.tinggal = True
        giliran, malam_dikabari = 0, False
        while True:
            malam = 13000 <= self.jam < 23000
            daftar = TEMPAT_IBU if self.wanita else TEMPAT
            if malam:
                nama, tempat, ucapan = "singgasana", TAHTA, "Sudah malam. Presiden beristirahat di istana."
                if self.wanita:
                    tempat, ucapan = TAHTA_IBU, "Sudah malam, ayo istirahat."
            else:
                nama, tempat, ucapan = daftar[giliran % len(daftar)]
                giliran += 1
            yield from self.jalan_ke(*tempat)
            orang = self.pemain.get(self.bos)
            dekat = orang and math.dist(self.kaki, orang[1]) < 24
            if dekat and time.time() - self.waktu_celoteh > 40 and not (malam and malam_dikabari):
                self.waktu_celoteh = time.time()
                malam_dikabari = malam
                self.chat(ucapan)
            if not malam:
                malam_dikabari = False
            if nama == "bendera":                            # hormat ke bendera
                self.lompat_mulai, self.tanah = time.time(), self.kaki[1]
            selesai = time.time() + random.uniform(8, 16)
            while time.time() < selesai:
                orang = self.pemain.get(self.bos)
                if orang and math.dist(self.kaki, orang[1]) < 6:        # tatap tamu
                    self.hadap(*(b - a for a, b in zip(self.kaki, orang[1])))
                else:
                    x, y, z = self.titik(9, 1, -20) if nama != "bendera" else self.titik(5, 9, -6)
                    self.hadap(x - self.kaki[0], y - self.kaki[1] - MATA + 1, z - self.kaki[2])
                yield

    def mulai_tugas(self, generator):
        self.mode_lama = self.mode if self.mode in ("ikuti", "jaga") else "ikuti"
        self.mode, self.sasaran, self.incar = "tugas", None, None
        self.tugas = generator

    def urusan_istana(self, k):
        if k in ("bangun istana", "buat istana", "istana", "bikin istana") and self.wanita:
            self.chat("Biar Presiden yang membangun istananya.")
        elif k in ("bangun istana", "buat istana", "istana", "bikin istana"):
            if not self.presiden:
                self.chat("Jadikan saya presiden dulu: ketik jadi presiden.")
            elif not self.operator:
                self.chat("Saya belum punya kuasa. Jadikan saya Operator dulu.")
            elif self.murni:
                self.chat("Maaf, tanpa OpenSSL saya tidak bisa membaca dunia.")
            else:
                self.batal()
                lama = self.istana
                alasan = self.rancang()
                if alasan:
                    self.istana = lama
                    self.chat(alasan)
                else:
                    self.mulai_tugas(self.bangun_istana())
        elif k in ("pulang", "pulang ke istana"):
            self.batal()
            self.istana = self.muat_istana() or self.istana
            if self.istana:
                self.mulai_tugas(self.pulang())
            else:
                self.chat("Saya belum punya istana. Ketik bangun istana.")
        else:
            return False
        return True

    def dengar(self, siapa, pesan):
        siapa = siapa.strip()
        if siapa in NAMA_BOT:
            return
        if not self.wanita:
            print(f"<{siapa}> {pesan}", flush=True)
        for eid, (nama, _) in self.pemain.items():
            if nama == siapa and eid != self.bos:
                self.pilih_bos(eid)
        k = pesan.lower().strip(" .!?")
        untuk = None
        for awalan in PANGGILAN_WANITA:
            if k.startswith(awalan):
                untuk, k = "wanita", k[len(awalan):]
                break
        else:
            for awalan in PANGGILAN_PRIA:
                if k.startswith(awalan):
                    untuk, k = "pria", k[len(awalan):]
                    break
            else:
                if k.startswith("semua "):
                    untuk, k = "semua", k[6:]
        if untuk is None:
            untuk = "semua" if k in BERSAMA else "pria"
        if untuk == ("pria" if self.wanita else "wanita"):
            return
        if k in ("ikuti", "ikut", "ikut aku", "follow", "diam", "tunggu", "stop", "berhenti",
                 "sini", "kemari", "ke sini", "jaga", "jaga aku", "jaga saya", "batal"):
            keluar_istana = self.terbang or bool(self.tugas and self.istana)
            self.batal()
            if keluar_istana and k in ("ikuti", "ikut", "ikut aku", "follow", "jaga", "jaga aku",
                                       "jaga saya") and self.bos in self.pemain:
                self.kaki = list(self.pemain[self.bos][1])     # jangan menembus dinding istana
                self.tanah = self.kaki[1]
                self.jejak.clear()
        if k in ("ikuti", "ikut", "ikut aku", "follow", "diam", "tunggu", "stop", "berhenti", "sini", "kemari",
                 "ke sini", "jaga", "jaga aku", "jaga saya", "batal", "tebang rl", "tebang otak", "tebang", "tebang kayu", "cari kayu",
                 "ambil kayu", "kayu", "jadi presiden"):
            self.mandiri = self.bebas = self.meniru = False   # perintahmu selalu menang atas kemauan bot
            self.terbang = False
        if k in ("lindungi", "lindungi rumah", "lindungi hapus"):
            Lindung.muat()
            if k == "lindungi hapus":
                Lindung.area.clear()
                Lindung.petak.clear()
                self.chat("Semua perlindungan dihapus.")
            else:
                pos = next((p for n, p in list(self.pemain.values()) if n == siapa), self.kaki)
                Lindung.area.append((round(pos[0], 1), round(pos[2], 1), 12))
                self.chat("Baik. Dalam 12 blok dari sini saya tidak akan menambang.")
            Lindung.simpan()
            return
        kata = k.split()
        if len(kata) >= 2 and kata[0] == "saya" and kata[1] in ("rakit", "racik", "craft"):
            barang = " ".join(w for w in kata[2:] if w != "kayu")
            if not self.rekaman:
                self.chat("Ketik rekam nyala dulu supaya tercatat.")
            elif not barang:
                self.chat("Sebutkan barangnya, misalnya: saya rakit beliung")
            else:
                self.rinci_tulis({"t": "racik", "barang": barang})
                self.chat("Dicatat: kamu meracik %s." % barang)
            return
        if len(kata) == 2 and kata[0] in ("taruh", "letakkan") and kata[1] in BENDA:
            self.racik_mati = False
            self.minta_tas()
            self.racik_antre = (time.time() + 1.2, "taruh " + kata[1])
            return
        if kata and kata[0] in ("rakit", "racik", "craft"):
            nama = " ".join(kata[1:])
            if nama not in RESEP and nama != "alat":
                self.chat("Ketik rakit + papan, stik, meja, obor, tungku, peti, pintu, atau alat.")
                self.antre_chat.append("Alat: kapak, beliung, pedang, sekop, cangkul (boleh tambah batu / besi)")
                return
            self.racik_mati = False
            self.minta_tas()
            self.racik_antre = (time.time() + 1.2, nama)
            return
        if k == "saya makan":
            if self.rekaman:
                self.rinci_tulis({"t": "makan"})
                self.chat("Dicatat: kamu makan.")
            else:
                self.chat("Ketik rekam nyala dulu.")
            return
        if k == "titik rumah":
            pos = next((p for n, p in list(self.pemain.values()) if n == siapa), self.kaki)
            self.titik_rumah = [round(pos[0], 1), round(pos[2], 1)]
            self.rumah = tuple(math.floor(v) for v in (pos[0], pos[1] + 0.2, pos[2]))
            self.chat("Rumah dicatat di sini.")
            return
        kata = k.split()
        if len(kata) == 2 and kata[0] == "tujuan":
            if kata[1] not in TUJUAN + ("kosong",):
                self.chat("Tujuan: " + ", ".join(TUJUAN) + ", kosong")
                return
            baru = None if kata[1] == "kosong" else kata[1]
            if self.meniru:
                self.tiru_tujuan_kegiatan = baru
                self.chat("Tujuan saya: %s" % (baru or "bebas"))
            else:
                self.rekam_tujuan = baru
                self.chat("Tujuanmu dicatat: %s" % (baru or "kosong"))
            return
        awalan = len(kata) == 2 and kata[0] == "tiru" and kata[1] in TUJUAN
        if awalan:
            self.tiru_tujuan_kegiatan, k = kata[1], "tiru"
        elif k == "tiru":
            self.tiru_tujuan_kegiatan = None
        if k == "tiru":
            if self.murni:
                self.chat("Maaf, tanpa OpenSSL saya tidak bisa membaca dunia.")
            else:
                self.mulai_tiru()
            return
        if k in ("tiru mati", "hidup", "hidup sendiri", "bebas", "hidup mati", "sembunyi", "mandiri",
                 "mandiri nyala"):
            self.meniru = False
        if k == "tiru mati":
            self.batal()
            self.mode = "ikuti"
            self.chat("Baik, saya kembali ikut kamu.")
            return
        if k in ("hidup", "hidup sendiri", "bebas"):
            if self.murni:
                self.chat("Maaf, tanpa OpenSSL saya tidak bisa membaca dunia.")
                return
            self.mulai_hidup()
            return
        if k in ("hidup mati", "sembunyi", "mandiri", "mandiri nyala"):
            self.batal()
            self.bebas = False
            if k == "hidup mati":
                self.mode = "ikuti"
                self.chat("Baik, saya kembali ikut kamu.")
                return
        if k == "sembunyi":
            if self.mulai_sembunyi():
                self.chat("Saya bersembunyi. Ketik muncul untuk memanggil saya.")
            return
        if self.sembunyi and k not in ("rekam", "rekam nyala", "rekam mati", "bagus", "salah", "tas", "posisi",
                                       "bantuan", "foto", "screenshot", "ss", "lihat", "foto depan"):
            self.akhiri_sembunyi()              # perintah lain memanggilmu keluar
        if k == "muncul":
            self.mode = "ikuti"
            self.chat("Saya di sini.")
            return
        if k in ("rekam", "rekam nyala", "rekam mati", "bagus", "salah", "harus ikut", "harus lawan",
                 "harus lari", "harus tebang", "harus istirahat"):
            self.rekam_perintah(k)
            return
        if k in ("mandiri", "mandiri nyala", "mandiri mati"):
            self.batal()
            self.mandiri = False
            if k == "mandiri mati":
                self.mode = "ikuti"
                self.chat("Baik, saya ikut perintahmu saja.")
                return
            try:
                self.kegiatan = self.kegiatan or Otak.muat("otak_kegiatan.json")
            except (OSError, ValueError, KeyError) as e:
                print("(Otak kegiatan gagal dibaca: %r)" % e, flush=True)
            if not self.kegiatan:
                self.chat("File otak_kegiatan (.pth atau .json) tidak ada atau rusak.")
                return
            self.mandiri_lupa()
            self.mandiri, self.mode, self.sasaran = True, "ikuti", None
            self.minta_tas()
            self.chat("Mandiri nyala. Saya putuskan sendiri mau apa.")
            return
        if self.urusan_presiden(k, siapa) or self.urusan_istana(k):
            return
        if k in ("tebang rl", "tebang otak"):
            self.batal()
            if self.murni:
                self.chat("Maaf, tanpa OpenSSL saya tidak bisa membaca dunia.")
                return
            self.otak_kayu = self.otak_kayu or Otak.muat("otak_kayu.json")
            if not self.otak_kayu:
                self.chat("File otak_kayu.pth tidak ada.")
                return
            self.meniru = self.bebas = self.mandiri = False
            self.mode_lama = "ikuti"
            self.mode, self.sasaran, self.incar = "tugas", None, None
            self.tugas = self.tebang_rl()
            self.minta_tas()
            return
        if k in ("tebang", "tebang kayu", "cari kayu", "ambil kayu", "kayu"):
            self.batal()
            if self.murni:
                self.chat("Maaf, tanpa OpenSSL saya tidak bisa membaca dunia.")
                return
            self.mode_lama = self.mode if self.mode != "diam" else "ikuti"
            self.mode, self.sasaran, self.incar = "tugas", None, None
            self.tugas = self.tebang()
            self.minta_tas()
        elif k == "tas":
            self.minta_tas()
            pedang = next((PEDANG[n][0] for n, _ in self.tas.values() if n in PEDANG), None)
            self.chat(f"Kayu: {self.jumlah(KAYU)}. " + (f"Pedang {pedang}." if pedang else "Tanpa pedang."))
        elif k in ("ikuti", "ikut", "ikut aku", "follow"):
            self.mode = "ikuti"
            self.sasaran = None
            self.chat("Oke, saya ikut kamu.")
        elif k == "minggir":
            self.batal()
            self.beri_jalan(0.0, paksa=True)
            self.chat("Silakan lewat." if self.minggir_rute else "Saya tidak bisa minggir dari sini.")
        elif k in ("diam", "tunggu", "stop", "berhenti", "hentikan", "batal"):
            self.mode = "diam"
            self.sasaran = None
            self.jejak.clear()
            self.chat("Saya tunggu di sini.")
        elif k in ("sini", "kemari", "ke sini"):
            if self.bos in self.pemain:
                self.kaki = list(self.pemain[self.bos][1])
                if self.wanita:                                 # jangan menumpuk
                    x, y, z = self.kaki
                    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                        if self.bisa_berdiri(math.floor(x) + dx, math.floor(y + 0.2), math.floor(z) + dz):
                            self.kaki = [x + dx, y, z + dz]
                            break
                self.tanah = self.kaki[1]
                self.jejak.clear()
                self.mode = "ikuti"
                self.chat("Saya datang.")
            else:
                self.chat("Saya belum melihat kamu. Coba jalan sedikit.")
        elif k in ("jaga", "jaga aku", "jaga saya"):
            self.mode = "jaga"
            self.diingatkan.clear()
            self.abaikan.clear()
            self.chat("Siap, saya jaga kamu.")
            self.minta_tas()
        elif k in ("pedang", "senjata"):
            self.minta_tas()
            self.jawab_pedang = time.time() + 1.5
        elif k in ("foto", "screenshot", "ss", "lihat", "foto depan"):
            self.foto(siapa, depan=k == "foto depan")
        elif k in ("otak", "otak nyala", "otak mati"):
            if k == "otak mati":
                self.otak_aktif = False
                self.jejak.clear()
                self.chat("Otak dimatikan, saya ikut jejakmu lagi.")
            elif k == "otak nyala":
                try:
                    self.otak = self.otak or Otak.muat()
                except (OSError, ValueError, KeyError) as e:
                    print("(Otak gagal dibaca: %r)" % e, flush=True)
                if self.otak:
                    self.otak_lupa()
                    self.otak_aktif, self.mode = True, "ikuti"
                    self.chat("Otak nyala. Saya cari jalan sendiri.")
                else:
                    self.chat("File otak_steve (.pth atau .json) tidak ada atau rusak.")
            else:
                self.chat("Otak sedang " + ("nyala." if self.otak_aktif else "mati. Ketik: otak nyala"))
        elif k == "lompat":
            self.lompat_mulai = time.time()
            self.tanah = self.kaki[1]
            self.chat("Hop!")
        elif k == "posisi":
            self.chat("Saya di x=%d y=%d z=%d" % tuple(math.floor(v) for v in self.kaki))
        elif k in ("bantuan", "help") and self.wanita:
            self.chat("Awali dengan wanita: ikuti, diam, sini, jaga, tebang, rakit, taruh meja, tas, pedang, foto, pulang")
        elif k in ("bantuan", "help"):
            self.chat("Perintah: ikuti, diam, sini, jaga, tebang, rakit, taruh meja, tas, pedang, foto, minggir, sembunyi, hidup, tiru, lindungi, otak nyala, mandiri, rekam nyala, jadi presiden")

    # ── otak gerak ──
    def otak_lupa(self):
        self.otak_tuju = None           # petak yang sedang dituju
        self.otak_pernah = {}           # (x, z) -> berapa kali diinjak
        self.otak_dekat, self.otak_buntu = 1e9, 0
        self.otak_sasaran = None
        self.otak_rute = deque()        # jalan cadangan dari pencari jalan

    def otak_langkah(self, x, y, z, a):
        """Petak hasil melangkah ke arah a, atau None kalau tidak bisa (aturan sama dengan A*)."""
        dx, dz = ARAH_OTAK[a]
        for dy in (0, 1, -1, -2, -3):
            n = (x + dx, y + dy, z + dz)
            if self.bisa_berdiri(*n):
                if dy > 0 and self.blok(x, y + 2, z) not in TEMBUS:
                    return None
                if dy < 0 and self.blok(n[0], y + 1, n[2]) not in TEMBUS:
                    return None
                return n
        return None

    def otak_lihat(self, asal, sasaran):
        x, y, z = asal
        r = self.otak.r
        tutup, tinggi, pernah = [], [], []
        for dx in range(-r, r + 1):
            for dz in range(-r, r + 1):
                for dy in (0, 1, -1, 2, -2, 3, -3):
                    if self.bisa_berdiri(x + dx, y + dy, z + dz):
                        tutup.append(0.0)
                        tinggi.append(dy / 3)
                        break
                else:
                    tutup.append(1.0)
                    tinggi.append(0.0)
                pernah.append(min(self.otak_pernah.get((x + dx, z + dz), 0), 4) / 4)
        ex, ez = sasaran[0] - x, sasaran[2] - z
        jauh = math.hypot(ex, ez)
        return tutup + tinggi + pernah + [ex / max(jauh, 1), ez / max(jauh, 1), min(jauh, 32) / 32,
                                          max(-4, min(4, sasaran[1] - y)) / 4]

    def otak_pilih(self, sasaran):
        """Petak berikutnya menurut otak, atau None kalau buntu."""
        x, y, z = asal = self.sel()
        if self.otak_sasaran is None or math.dist(self.otak_sasaran, sasaran) > 3:
            self.otak_pernah, self.otak_dekat, self.otak_buntu = {}, 1e9, 0
            self.otak_sasaran = sasaran
        self.otak_pernah[(x, z)] = self.otak_pernah.get((x, z), 0) + 1
        jauh = abs(sasaran[0] - x) + abs(sasaran[2] - z)
        if jauh < self.otak_dekat:
            self.otak_dekat, self.otak_buntu = jauh, 0
        else:
            self.otak_buntu += 1
        if self.otak_buntu > 60 or self.otak_pernah[(x, z)] > 6:
            return None
        pilihan = [self.otak_langkah(x, y, z, a) for a in range(4)]
        if not any(pilihan):
            return None
        skor = self.otak.skor(self.otak_lihat(asal, sasaran))
        return pilihan[max((a for a in range(4) if pilihan[a]), key=lambda a: skor[a])]

    def otak_gerak(self, dt, bos):
        """Satu gerakan ke arah bos dengan otak. Kalau otak buntu, pakai pencari jalan."""
        sisa = (6.5 if math.dist(self.kaki, bos) > 8 else 4.3) * dt
        while sisa > 0:
            if self.otak_tuju is None:
                sasaran = tuple(math.floor(v) for v in (bos[0], bos[1] + 0.2, bos[2]))
                if self.otak_rute:
                    self.otak_tuju = self.otak_rute.popleft()
                else:
                    self.otak_tuju = self.otak_pilih(sasaran)
                    if self.otak_tuju is None:
                        jalan = self.cari_jalan(self.sekitar(*sasaran))
                        self.otak_lupa()
                        if not jalan:
                            self.otak_buntu += 1
                            return False        # dua-duanya gagal: pakai cara lama (jejak)
                        print("(Otak buntu, pakai pencari jalan dulu.)", flush=True)
                        self.otak_rute.extend(jalan)
                        continue
            tuju = (self.otak_tuju[0] + 0.5, self.otak_tuju[1], self.otak_tuju[2] + 0.5)
            jarak = math.dist(self.kaki, tuju)
            if jarak > 3:                       # dipindah (teleport / tugas lain): mulai lagi
                self.otak_lupa()
                break
            if math.hypot(tuju[0] - self.kaki[0], tuju[2] - self.kaki[2]) > 0.05:
                self.hadap(tuju[0] - self.kaki[0], 0, tuju[2] - self.kaki[2])
            if jarak <= sisa:
                sisa -= jarak
                self.kaki = list(tuju)
                self.otak_tuju = None
                if math.hypot(bos[0] - tuju[0], bos[2] - tuju[2]) <= self.jarak and abs(bos[1] - tuju[1]) <= 2.5:
                    break
            else:
                self.kaki = [a + (b - a) * sisa / jarak for a, b in zip(self.kaki, tuju)]
                sisa = 0
        self.jejak.clear()
        return True

    # ── rekam: kumpulkan data latihan untuk Google Colab ──
    def rekam_tulis(self, data):
        with open(self.rekaman, "a") as f:
            f.write(json.dumps(data, separators=(",", ":")) + "\n")
        self.rekam_n[data["t"]] += 1

    def rekam_langkah(self, pos):
        """Catat tiap kali pemain pindah satu petak: keadaan sekitarnya + petaknya."""
        x, y, z = sel = (math.floor(pos[0]), math.floor(pos[1] + 0.2), math.floor(pos[2]))
        lama = self.rekam_sel
        if sel == lama or not self.bisa_berdiri(x, y, z):      # belum pindah / melompat / terbang
            return
        if lama is None or abs(x - lama[0]) + abs(z - lama[2]) != 1 or not -3 <= y - lama[1] <= 1:
            self.rekam_ruas += 1                               # jejak terputus: mulai ruas baru
        self.rekam_sel = sel
        tinggi = []
        for dx in range(-5, 6):
            for dz in range(-5, 6):
                tinggi.append(next((dy for dy in (0, 1, -1, 2, -2, 3, -3)
                                    if self.bisa_berdiri(x + dx, y + dy, z + dz)), None))
        self.rekam_tulis({"t": "jalan", "ruas": self.rekam_ruas, "p": sel, "h": tinggi})

    # contoh dari permainanmu sendiri: kegiatanmu ditebak dari apa yang terlihat
    def contoh_lupa(self):
        self.kamu_pukul, self.kamu_tebang, self.kamu_kayu = 0.0, 0.0, 0
        self.kamu_luka = deque(maxlen=8)
        self.contoh_waktu, self.contoh_jarak = 0.0, None
        self.kamu_pos, self.kamu_gerak, self.kamu_diam_n = None, 0.0, 0
        self.contoh_terakhir = {}           # pilihan -> kapan terakhir dicatat

    def contoh_lihat(self, bos):
        """Angka yang sama dengan mandiri_lihat(), tapi dilihat dari tempatmu."""
        kini = time.time()
        monster = sorted((math.hypot(x - bos[0], z - bos[2]), j) for j, x, y, z in list(self.mob.values())
                         if j in MONSTER and abs(y - bos[1]) < 5 and math.hypot(x - bos[0], z - bos[2]) <= 12)
        if kini - self.waktu_pohon > 20 and not self.tugas:
            self.waktu_pohon = kini
            self.pohon_ada = not self.murni and any(math.dist((p[1], p[3], p[4]), bos) < 24
                                                    for p in self.cari_pohon(bos))
        return [round(v, 3) for v in (
            0.1, float(bool(monster)), monster[0][0] / 12 if monster else 1.0,
            float(bool(monster) and monster[0][1] == 33), min(len(monster), 3) / 3,
            float(self.pegangan.get(self.bos) in PEDANG),
            min(sum(kini - t < 15 for t in self.kamu_luka), 3) / 3, min(self.kamu_kayu / 32, 1),
            float(self.pohon_ada or kini - self.kamu_tebang < 10), float(13000 <= (self.jam or 0) < 23000),
            float(kini - self.kamu_tebang < 4), float(kini - self.kamu_gerak > 5))]

    def contoh_catat(self, a, jeda):
        """a: 0 ikut/jalan, 1 lawan, 2 lari, 3 tebang, 4 istirahat. jeda = jarak waktu antar catatan."""
        bos = self.pemain.get(self.bos)
        if not bos or time.time() - self.contoh_terakhir.get(a, 0) < jeda:
            return
        self.contoh_terakhir[a] = time.time()
        self.rekam_tulis({"t": "contoh", "x": self.contoh_lihat(bos[1]), "a": a})

    def contoh_amati(self):
        """Dipanggil terus: tebak apakah kamu sedang kabur, diam, atau berjalan santai."""
        kini = time.time()
        bos = self.pemain.get(self.bos)
        if not bos or kini - self.contoh_waktu < 1.5:
            return
        self.contoh_waktu, pos = kini, bos[1]
        if self.kamu_pos is None or math.dist(self.kamu_pos, pos) > 1:
            self.kamu_pos, self.kamu_gerak, self.kamu_diam_n = list(pos), kini, 0
        dekat = min((math.hypot(x - pos[0], z - pos[2]) for j, x, y, z in list(self.mob.values())
                     if j in MONSTER and abs(y - pos[1]) < 5), default=99)
        lama, self.contoh_jarak = self.contoh_jarak, dekat
        sibuk = kini - self.kamu_pukul < 4 or kini - self.kamu_tebang < 6
        if sibuk:
            return
        if lama is not None and lama <= 10 and 2 < dekat - lama < 12:
            self.contoh_catat(2, 1.5)                               # menjauhi monster
        elif dekat > 12 and kini - self.kamu_gerak > 8 and self.kamu_diam_n < 4:
            self.kamu_diam_n += 1                                   # dibatasi: bisa jadi HP ditinggal
            self.contoh_catat(4, 5)
        elif dekat > 12 and kini - self.kamu_gerak < 2:
            self.contoh_catat(0, 6)

    # rekaman rinci: bahan untuk otak berurutan yang meniru kebiasaanmu
    def rinci_lupa(self):
        self.waktu_rinci, self.ayun_waktu = 0.0, 0.0
        self.waktu_pintu, self.waktu_makan = 0.0, 0.0
        self.ayun_n, self.rinci_n = 0, {"saat": 0, "pasang": 0, "hancur": 0, "ayun": 0, "ganti": 0, "reward": 0}

    def rinci_tulis(self, data):
        data["w"] = round(time.time(), 2)
        with open(self.rekaman, "a") as f:
            f.write(json.dumps(data, separators=(",", ":")) + "\n")

    def rinci_amati(self):
        """Dua kali sedetik: di mana kamu, menghadap ke mana, memegang apa, ada apa di sekitarmu."""
        kini = time.time()
        bos = self.pemain.get(self.bos)
        if not bos or kini - self.waktu_rinci < 0.5:
            return
        self.waktu_rinci = kini
        x, y, z = bos[1]
        sel = (math.floor(x), math.floor(y + 0.2), math.floor(z))
        # blok di sekitarmu: 5 x 4 x 5 petak (dari satu di bawah kaki sampai dua di atas)
        sekitar = [self.blok(sel[0] + dx, sel[1] + dy, sel[2] + dz)
                   for dx in range(-2, 3) for dy in range(-1, 3) for dz in range(-2, 3)]
        mob = sorted([(round(a - x, 1), round(b - y, 1), round(c - z, 1), j)
                      for j, a, b, c in list(self.mob.values()) if math.hypot(a - x, c - z) < 16],
                     key=lambda m: math.hypot(m[0], m[2]))[:6]
        tambahan = {"luas": base64.b64encode(zlib.compress(bytes(self.lihat_luas(sel)), 9)).decode()}
        if self.rekam_tujuan:
            tambahan["tj"] = self.rekam_tujuan
        if self.titik_rumah:
            tambahan["rumah"] = self.titik_rumah
        self.rinci_tulis({**tambahan, "t": "saat", "p": [round(x, 2), round(y, 2), round(z, 2)],
                          "yaw": round(self.arah.get(self.bos, 0.0) % 360, 1), "pitch": round(self.pitch_bos, 1),
                          "pegang": self.pegangan.get(self.bos, 0), "ayun": self.ayun_n, "jam": self.jam,
                          "hujan": int(self.cuaca[0]), "blok": sekitar, "mob": mob})
        self.ayun_n = 0
        self.rinci_n["saat"] += 1

    def lihat_luas(self, sel):
        """Jenis blok 11 x 6 x 11 di sekitar satu petak."""
        return [jenis_blok(self.blok(sel[0] + dx, sel[1] + dy, sel[2] + dz))
                for dx in range(-5, 6) for dy in range(-2, 4) for dz in range(-5, 6)]

    def rinci_blok(self, x, y, z, lama, baru, data):
        """Blok berubah di dekatmu: kamu memasang atau menghancurkan?"""
        bos = self.pemain.get(self.bos)
        if not bos or lama is None or math.dist((x, y, z), bos[1]) > 7.5:
            return
        if lama == baru:            # pintu dibuka / ditutup: nomornya tetap, hanya keadaannya berubah
            if (baru in PINTU and math.dist((x, y, z), bos[1]) < 5 and time.time() - self.waktu_pintu > 1
                    and self.meta_ubah.get((x, y, z)) != data):
                self.waktu_pintu = time.time()
                self.rinci_tulis({"t": "pintu", "di": [x, y, z]})
            return
        if any(b.tugas or b.membangun for b in Bot.SEMUA):      # bot yang sedang mengubah dunia
            return
        cair = (0, 8, 9, 10, 11)
        if baru == 0 and lama not in cair:
            jenis, blok = "hancur", lama
        elif (lama in (0, 8, 9, 31, 78, 175) and baru not in cair
              and (time.time() - self.ayun_waktu < 1.5 or self.pegangan.get(self.bos) == baru)):
            jenis, blok = "pasang", baru
        else:
            return
        hadiah = {}
        if jenis == "hancur" and blok in (17, 162):     # RL: kamu menebang kayu -> reward
            hadiah["reward"] = 1
            self.rinci_n["reward"] += 1
            print("(reward +1: kayu, total %d)" % self.rinci_n["reward"], flush=True)
        self.rinci_tulis({**hadiah, "t": jenis, "blok": blok, "data": data, "di": [x, y, z],
                          "p": [round(v, 2) for v in bos[1]], "yaw": round(self.arah.get(self.bos, 0.0) % 360, 1),
                          "pegang": self.pegangan.get(self.bos, 0)})
        self.rinci_n[jenis] += 1

    def rekam_perintah(self, k):
        nama = ("ikut", "lawan", "lari", "tebang", "istirahat")
        if k == "rekam nyala":
            folder = "/sdcard/Download"
            folder = folder if os.access(folder, os.W_OK) else os.path.expanduser("~")
            self.rekaman = os.path.join(folder, "rekaman_%s.jsonl" % time.strftime("%Y%m%d_%H%M%S"))
            self.rekam_n = {"jalan": 0, "pilih": 0, "ajar": 0, "contoh": 0}
            self.rekam_sel = None
            self.rekam_tujuan = None
            self.contoh_lupa()
            self.rinci_lupa()
            print("(Merekam ke %s)" % self.rekaman, flush=True)
            self.chat("Saya rekam. Main saja seperti biasa.")
            return
        jumlah = "%(jalan)d langkah, %(contoh)d contoh kegiatan, %(ajar)d nilai" % self.rekam_n
        rinci = "%(saat)d saat, %(pasang)d pasang, %(hancur)d hancur, %(ayun)d ayunan, %(reward)d reward" % self.rinci_n
        if k == "rekam mati":
            if self.rekaman:
                self.rinci_tulis(dict({"t": "ringkasan"}, **self.rinci_n))
                print("(Rekaman berhenti: %s | %s)" % (jumlah, rinci), flush=True)
            self.rekaman = None
            self.chat("Rekaman berhenti: " + jumlah)
            self.antre_chat.append("Rinci: " + rinci)
        elif k == "rekam":
            self.chat(("Sedang merekam: " + jumlah) if self.rekaman else "Tidak merekam. Ketik: rekam nyala")
            if self.rekaman:
                self.antre_chat.append("Rinci: " + rinci)
        elif not self.rekaman:                  # bagus / salah / harus ...
            self.chat("Ketik rekam nyala dulu supaya nilaimu tersimpan.")
        elif not (self.mandiri and self.keputusan):
            self.chat("Nilai hanya bisa saat saya mandiri.")
        else:
            a = nama.index(k.split()[1]) if k.startswith("harus ") else None
            for x, dipilih in self.keputusan:
                self.rekam_tulis({"t": "ajar", "x": x, "a": dipilih if a is None else a,
                                  "nilai": -1 if k == "salah" else 1})
            self.keputusan.clear()
            if a is not None:
                self.paksa = (a, time.time() + 6)
                self.waktu_pilih = 0
            self.chat("Dicatat.")

    # ── racik ──
    def isi_bahan(self):
        """{bahan: banyak} dan {bahan: [(nama /clear, data, banyak)]} dari isi tas."""
        punya, rinci = {}, {}
        for _, (nomor, mentah) in sorted(self.tas.items()):
            for b, ids in BAHAN_ID.items():
                if nomor in ids:
                    r = Baca(mentah)
                    r.zz()
                    aux = r.zz()
                    punya[b] = punya.get(b, 0) + (aux & 0xFF)
                    rinci.setdefault(b, []).append((ids[nomor], aux >> 8, aux & 0xFF))
        return punya, rinci

    def meja_dekat(self):
        x, y, z = self.sel()
        return any(self.blok(x + dx, y + dy, z + dz) == 58
                   for dx in range(-4, 5) for dy in range(-2, 3) for dz in range(-4, 5))

    def pasang_meja(self, benda="meja"):
        """Taruh crafting table (atau tungku, peti, obor) di petak kosong di samping bot."""
        nomor, nama_blok, data = BENDA[benda]
        x, y, z = self.sel()
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (-1, -1), (1, -1), (-1, 1)):
            if self.blok(x + dx, y, z + dz) == 0 and self.blok(x + dx, y - 1, z + dz) not in (None, 0, 8, 9, 10, 11):
                self.perintah_game("setblock %d %d %d %s %d" % (x + dx, y, z + dz, nama_blok, data))
                self.perintah_game('clear "%s" %s -1 1' % (self.nama, nama_blok))
                self.ubah_blok(x + dx, y, z + dz, nomor)
                Lindung.petak.add((x + dx, y, z + dz))
                self.yaw = math.degrees(math.atan2(-dx, dz)) % 360
                return True
        return False

    def racik(self, nama, diam=False):
        """Racik satu barang sesuai resep. True = berhasil dikirim."""
        punya, rinci = self.isi_bahan()
        ada_meja = not self.murni and self.meja_dekat()
        meja_di_tas = self.jumlah((58,))
        punya["meja"] = meja_di_tas
        langkah, kurang = rencana_racik(nama, punya, ada_meja)
        if kurang:
            if not diam:
                self.chat("Bahan kurang: " + ", ".join("%d %s" % (n, NAMA_BAHAN[b]) for b, n in kurang.items()))
            return False
        dulu = self.jumlah((RESEP[nama][0],))
        for n in langkah:
            _, nama_give, banyak, bahan, perlu_meja = RESEP[n]
            if perlu_meja and not ada_meja:
                if not self.pasang_meja():
                    if not diam:
                        self.chat("Tidak ada tempat kosong untuk crafting table.")
                    return False
                ada_meja = True
            data_hasil = 0
            for b, butuh in bahan.items():
                for i, (nama_clear, data, ada) in enumerate(rinci.get(b, [])):
                    pakai = min(butuh, ada)
                    if pakai:
                        self.perintah_game('clear "%s" %s %d %d' % (self.nama, nama_clear, data, pakai))
                        rinci[b][i] = (nama_clear, data, ada - pakai)
                        butuh -= pakai
                        if b == "kayu":
                            data_hasil = (data & 3) + (4 if nama_clear == "log2" else 0)
                    if not butuh:
                        break
            self.perintah_game('give "%s" %s %d %d' % (self.nama, nama_give, banyak, data_hasil))
            produk = {"papan": "planks", "stik": "stick"}.get(n)
            if produk:
                rinci.setdefault(n, []).append((produk, data_hasil, banyak))
        self.kirim(0x2C, zz(1) + uv(self.eid))      # ayun tangan
        self.minta_tas()
        self.racik_cek = (time.time() + 3, nama, dulu, diam)
        print("(Racik: %s -> %s)" % (nama, ", ".join(langkah)), flush=True)
        return True

    def racik_urus(self):
        """Perintah racik yang menunggu isi tas terbaru, pemeriksaan hasil, dan racik otomatis."""
        kini = time.time()
        if self.racik_antre and kini >= self.racik_antre[0]:
            nama, self.racik_antre = self.racik_antre[1], None
            if nama.startswith("taruh"):
                self.taruh_benda(nama.split()[1], boleh_racik=nama.startswith("taruh "))
            elif nama == "alat":
                self.racik_alat(diam=False)
            else:
                self.racik(nama)
        if self.racik_cek and kini >= self.racik_cek[0]:
            _, nama, dulu, diam = self.racik_cek
            self.racik_cek = None
            if self.jumlah((RESEP[nama][0],)) > dulu:
                self.chat("Sudah jadi: " + nama + ".")
            else:
                self.chat("Racik gagal. Aktifkan Cheats dan jadikan saya Operator.")
                self.racik_mati = True
        if (self.meniru or self.bebas) and not self.racik_mati and kini - self.racik_waktu > 20 and not self.racik_cek:
            self.racik_waktu = kini
            self.minta_tas()
            self.racik_alat(diam=True)

    def taruh_benda(self, benda, boleh_racik):
        """Taruh benda dari tas; kalau belum punya, racik dulu."""
        if self.jumlah((BENDA[benda][0],)):
            if self.pasang_meja(benda):
                self.kirim(0x2C, zz(1) + uv(self.eid))
                self.chat("Sudah saya taruh: %s." % benda)
                self.minta_tas()
            else:
                self.chat("Tidak ada tempat kosong di dekat saya.")
        elif boleh_racik:
            if self.racik(benda):
                self.racik_antre = (time.time() + 4, "taruhlagi " + benda)
        else:
            self.chat("Saya belum punya %s." % benda)

    def racik_alat(self, diam):
        """Lengkapi alat yang belum punya, pakai bahan terbaik yang cukup."""
        for alat, ids in (("beliung", (270, 274, 257, 278, 285)), ("kapak", tuple(KAPAK)),
                          ("pedang", tuple(PEDANG))):
            if self.jumlah(ids):
                continue
            punya, _ = self.isi_bahan()
            punya["meja"] = self.jumlah((58,))
            for akhiran in (" besi", " batu", ""):
                if rencana_racik(alat + akhiran, punya, not self.murni and self.meja_dekat())[0]:
                    self.racik(alat + akhiran, diam)
                    return True                     # satu per satu, tunggu tas diperbarui
        if not diam:
            self.chat("Tidak ada alat yang bisa saya racik lagi (atau bahannya kurang).")
        return False

    # ── mandiri: otak memilih kegiatan sendiri ──
    def mandiri_lupa(self):
        self.pilihan, self.waktu_pilih = 0, 0.0
        self.waktu_luka = deque(maxlen=8)
        self.lari_rute, self.waktu_lari = deque(), 0.0
        self.pohon_ada, self.waktu_pohon, self.jeda_tebang = False, 0.0, 0.0
        self.bos_lama, self.waktu_bos_gerak = None, 0.0
        self.waktu_ucap, self.ucap_lama = 0.0, None

    def monster_dekat(self, bos):
        """[(jarak ke pemain atau bot, jenis, posisi)] yang jaraknya sampai 12 blok, terdekat dulu."""
        hasil = []
        for jenis, x, y, z in list(self.mob.values()):
            if jenis in MONSTER and abs(y - bos[1]) < 5:
                jarak = min(math.hypot(x - bos[0], z - bos[2]), math.hypot(x - self.kaki[0], z - self.kaki[2]))
                if jarak <= 12:
                    hasil.append((jarak, jenis, (x, y, z)))
        return sorted(hasil)

    def mandiri_lihat(self, bos):
        """12 angka, urutannya sama dengan Dunia.lihat() di otak/otak_kegiatan_latih.py."""
        kini = time.time()
        monster = self.monster_dekat(bos)
        if self.bos_lama is None or math.dist(self.bos_lama, bos) > 1:
            self.bos_lama, self.waktu_bos_gerak = list(bos), kini
        if kini - self.waktu_pohon > 20 and not self.tugas:
            self.waktu_pohon = kini
            self.pohon_ada = not self.murni and any(math.dist((p[1], p[3], p[4]), bos) < 24
                                                    for p in self.cari_pohon())
        return [min(math.dist(self.kaki, bos) / 30, 1), float(bool(monster)),
                monster[0][0] / 12 if monster else 1.0, float(bool(monster) and monster[0][1] == 33),
                min(len(monster), 3) / 3, float(self.punya_pedang()),
                min(sum(kini - t < 15 for t in self.waktu_luka), 3) / 3, min(self.jumlah(KAYU) / 32, 1),
                float(self.pohon_ada and kini > self.jeda_tebang), float(13000 <= (self.jam or 0) < 23000),
                float(bool(self.tugas)), float(kini - self.waktu_bos_gerak > 5)]

    def mandiri_putuskan(self, bos):
        kini = time.time()
        if kini - self.waktu_pilih < 1.5:
            return
        self.waktu_pilih = kini
        lihat = self.mandiri_lihat(bos)
        skor = self.kegiatan.skor(lihat)
        a = max(range(5), key=skor.__getitem__)         # ikut, lawan, lari, tebang, istirahat
        if kini < self.paksa[1]:
            a = self.paksa[0]                           # kamu baru saja bilang "harus ..."
        self.keputusan.append(([round(v, 3) for v in lihat], a))
        if self.rekaman:
            self.rekam_tulis({"t": "pilih", "x": self.keputusan[-1][0], "a": a})
        monster = self.monster_dekat(bos)
        if a in (1, 2) and not monster:
            a = 0
        if self.tugas:                                  # sedang menebang: hanya dihentikan kalau perlu
            if a in (1, 2) or math.dist(self.kaki, bos) > 24:
                self.jeda_tebang = kini + 20
                self.batal()
            else:
                return
        if a == 3 and (kini < self.jeda_tebang or self.murni or not self.pohon_ada):
            a = 0
        nama = MONSTER.get(monster[0][1], "monster") if monster else ""
        ucap = ("Oke, saya ikut kamu.", "Ada %s, saya lawan!" % nama, "Awas %s! Saya menjauh dulu." % nama,
                "Aman. Saya cari kayu dulu.", "Saya istirahat dulu.")[a]
        if a != self.ucap_lama and kini - self.waktu_ucap > 5:
            self.ucap_lama, self.waktu_ucap = a, kini
            print("(Mandiri: %s)" % ("ikut", "lawan", "lari", "tebang", "istirahat")[a], flush=True)
            self.antre_chat.append(ucap)
        if a != self.pilihan:
            self.sasaran, self.lari_rute = None, deque()
            self.jejak.clear()
            self.catat_jejak(bos)
        self.pilihan = a
        if a == 3:
            self.jeda_tebang = kini + 45                # satu pohon dulu, lalu jeda
            self.pohon_ada, self.waktu_pohon = False, 0.0
            self.mode_lama, self.mode = "ikuti", "tugas"
            self.tugas = self.tebang()
            self.minta_tas()

    def lari(self, dt, bos):
        """Menjauhi monster, tapi tidak jauh-jauh dari pemain."""
        monster = self.monster_dekat(bos)
        if not monster:
            return False
        kini = time.time()
        if not self.lari_rute and kini - self.waktu_lari > 1:
            self.waktu_lari = kini
            x, y, z = self.sel()
            petak = self.sekitar(x, y, z, 7)
            if petak:
                def nilai(c):
                    jauh = min(math.hypot(c[0] + .5 - m[2][0], c[2] + .5 - m[2][2]) for m in monster)
                    return min(jauh, 10) - 0.3 * math.hypot(c[0] + .5 - bos[0], c[2] + .5 - bos[2])
                self.lari_rute.extend(self.cari_jalan({max(petak, key=nilai)}, 1500) or [])
        sisa = 5.6 * dt
        while sisa > 0 and self.lari_rute:
            c = self.lari_rute[0]
            tuju = (c[0] + 0.5, c[1], c[2] + 0.5)
            jarak = math.dist(self.kaki, tuju)
            if math.hypot(tuju[0] - self.kaki[0], tuju[2] - self.kaki[2]) > 0.05:
                self.hadap(tuju[0] - self.kaki[0], 0, tuju[2] - self.kaki[2])
            if jarak <= sisa:
                sisa -= jarak
                self.kaki = list(tuju)
                self.lari_rute.popleft()
            else:
                self.kaki = [a + (b - a) * sisa / jarak for a, b in zip(self.kaki, tuju)]
                sisa = 0
        return True

    # ── tiru: bertindak seperti kebiasaanmu, dipilih jaringan berurutan ──
    def tiru_lupa(self):
        self.tiru_h, self.tiru_aksi, self.tiru_belok = None, 0, 1
        self.tiru_waktu, self.tiru_tujuan, self.tiru_diam = 0.0, None, 0
        self.tiru_pasang, self.tiru_pitch, self.tiru_susul = 0, 0.0, None
        self.tiru_lanjut, self.tiru_laju = None, 4.3

    def mulai_tiru(self):
        self.batal()
        self.akhiri_sembunyi()
        self.mandiri = self.bebas = False
        if not self.tiru:
            self.chat("File otak tiru tidak ada atau rusak.")
            return
        self.tiru_lupa()
        Lindung.muat()
        self.rumah = self.sel()
        if self.titik_rumah:
            self.rumah = (math.floor(self.titik_rumah[0]), self.rumah[1], math.floor(self.titik_rumah[1]))
        self.meniru, self.mode, self.mode_lama = True, "tiru", "tiru"
        self.minta_tas()
        self.chat("Saya coba hidup dengan kebiasaanmu. Ketik tiru mati untuk berhenti.")

    def tiru_fitur(self):
        x, y, z = self.sel()
        blok = [self.blok(x + dx, y + dy, z + dz)
                for dx in range(-2, 3) for dy in range(-1, 3) for dz in range(-2, 3)]
        mob = [(a - self.kaki[0], b - self.kaki[1], c - self.kaki[2], j) for j, a, b, c in list(self.mob.values())
               if math.hypot(a - self.kaki[0], c - self.kaki[2]) < 16]
        pegang = self.tas.get(self.slot, (0,))[0]
        ciri = fitur_tiru(blok, pegang, self.tiru_pitch, self.jam, self.cuaca[0], mob, self.yaw,
                          self.tiru_aksi, self.tiru_belok)
        if getattr(self.tiru, "isi", len(ciri)) > len(ciri):          # otak bertujuan
            ciri += fitur_tambahan(self.tiru_tujuan_kegiatan, self.kaki, self.yaw,
                                   (self.rumah[0] + 0.5, self.rumah[2] + 0.5), self.lihat_luas((x, y, z)))
        return ciri

    def jalani_tiru(self, dt):
        self.dt = dt
        if self.tugas:                              # sedang menambang / memasang
            try:
                next(self.tugas)
            except StopIteration:
                self.tugas = None
                if self.tiru_susul is not None:     # selesai menambang / memasang sambil jalan: melangkah
                    self.tiru_tujuan, self.tiru_susul = self.otak_langkah(*self.sel(), self.tiru_susul), None
            return
        if self.tiru_tujuan:                        # sedang melangkah
            sisa = self.tiru_laju * dt              # jarak yang boleh ditempuh detak ini
            while self.tiru_tujuan:
                c = self.tiru_tujuan
                tuju = (c[0] + 0.5, c[1], c[2] + 0.5)
                jarak = math.dist(self.kaki, tuju)
                if jarak > 3:                       # posisi dipindah game: batalkan
                    self.tiru_tujuan, self.tiru_lanjut = None, None
                elif jarak <= sisa + 1e-6:          # sampai; sisa jaraknya dipakai untuk petak berikutnya
                    self.kaki, sisa, self.tiru_tujuan = list(tuju), sisa - jarak, None
                    if self.tiru_lanjut:
                        arah, banyak = self.tiru_lanjut
                        self.tiru_tujuan = self.otak_langkah(*c, arah)
                        self.tiru_lanjut = (arah, banyak - 1) if banyak > 1 and self.tiru_tujuan else None
                else:
                    self.kaki = [a + (b - a) * sisa / jarak for a, b in zip(self.kaki, tuju)]
                    break
            if self.tiru_tujuan:
                return                              # selesaikan dulu langkahnya, baru berpikir lagi
        kini = time.time()
        if kini - self.tiru_waktu < 0.5:            # sama dengan jarak antar catatan rekaman
            return
        self.tiru_waktu = kini
        h = self.tiru_h
        if h is None and not isinstance(self.tiru, OtakTiruTorch):
            h = [0.0] * len(self.tiru.d["gru_h"][0])
        keluar, self.tiru_h = self.tiru.langkah(self.tiru_fitur(), h)
        aksi, belok = undi(keluar["aksi"]), undi(keluar["belok"])
        self.tiru_diam = self.tiru_diam + 1 if aksi == 0 else 0
        if self.tiru_diam > 12:                     # terlalu lama bengong: cari suasana lain
            aksi, belok, self.tiru_diam = 1, random.choice((0, 2)), 0
        self.tiru_aksi, self.tiru_belok = aksi, belok
        if TIRU_AKSI[aksi] == "racik":              # kapan meracik dari otak, apa yang diracik dari resep
            if not (self.racik_mati or self.racik_cek) and kini - self.racik_waktu > 5:
                self.racik_waktu = kini
                self.racik_alat(diam=True)
            return
        self.yaw = (self.yaw + (-35, 0, 35)[belok]) % 360
        if math.hypot(self.kaki[0] - self.rumah[0], self.kaki[2] - self.rumah[2]) > 30:     # jangan kejauhan
            self.yaw = math.degrees(math.atan2(self.kaki[0] - self.rumah[0], self.rumah[2] - self.kaki[2])) % 360
        self.pitch, self.tiru_pitch = 0.0, 0.0
        monster = [m for m in self.monster_dekat(list(self.kaki)) if m[0] < 4]
        if monster and (aksi == 7 or self.punya_pedang()):
            self.sasaran = None
            self.jaga(dt, list(self.kaki))
            return
        (fx, fz), (rx, rz) = kuadran(self.yaw)
        x, y, z = self.sel()
        nama_aksi = TIRU_AKSI[aksi]
        # satu keputusan = 0,5 detik, jadi jaraknya dibuat pas: jalan 2 petak, lari 3, pelan 1
        self.tiru_lanjut, self.tiru_laju = None, {"lari": 6.0, "pelan": 2.0}.get(nama_aksi, 4.0)
        if nama_aksi in ("lompat", "lari", "pelan"):
            arah = ARAH_OTAK.index((fx, fz))
            atas = (x + fx, y + 1, z + fz)
            if nama_aksi == "lompat" and self.bisa_berdiri(*atas) and self.blok(x, y + 2, z) in TEMBUS:
                self.tiru_tujuan = atas
            else:
                self.tiru_tujuan = self.otak_langkah(x, y, z, arah)
            if not self.tiru_tujuan:
                self.yaw = (self.yaw + random.choice((-90, 90))) % 360
            elif nama_aksi != "pelan":
                self.tiru_lanjut = (arah, 2 if nama_aksi == "lari" else 1)
        elif nama_aksi == "ganti":
            if "barang" in keluar:
                self.tiru_ganti(undi(keluar["barang"]))
        elif nama_aksi == "pintu":
            self.tiru_pintu(x, y, z, fx, fz)
        elif nama_aksi == "makan":
            slot = next((i for i in self.tas if i < 9 and self.tas[i][0] in MAKANAN), None)
            if slot is not None:
                self.slot = slot
                self.pegang()
                self.tugas = self.tiru_makan()
        elif 1 <= aksi <= 4:
            arah = ((fx, fz), (-fx, -fz), (-rx, -rz), (rx, rz))[aksi - 1]
            tujuan = self.otak_langkah(x, y, z, ARAH_OTAK.index(arah))
            if tujuan:
                self.tiru_tujuan = tujuan
                self.tiru_lanjut = (ARAH_OTAK.index(arah), 1)
            else:                                   # mentok: berputar
                self.yaw = (self.yaw + random.choice((-90, 90))) % 360
        elif aksi in (5, 6):
            jalan = undi(keluar["jalan"]) if "jalan" in keluar else 0
            arah = ((fx, fz), (-fx, -fz), (-rx, -rz), (rx, rz))
            self.tiru_susul = ARAH_OTAK.index(arah[jalan - 1]) if jalan else None
            dy = undi(keluar["tinggi"]) - 1
            petak = (x + fx, y + dy, z + fz)
            self.hadap(petak[0] + 0.5 - self.kaki[0], petak[1] + 0.5 - self.kaki[1] - MATA,
                       petak[2] + 0.5 - self.kaki[2])
            self.tiru_pitch = self.pitch
            if aksi == 5:
                self.tugas = self.tambang(*petak)
            else:
                k = undi(keluar["bahan"])
                self.tugas = self.taruh(petak, TIRU_BAHAN[k] if k < len(TIRU_BAHAN) else 5)
        elif aksi == 7:
            self.kirim(0x2C, zz(1) + uv(self.eid))

    def tiru_ganti(self, jenis):
        """Pegang barang jenis itu kalau ada di hotbar."""
        if jenis == 0:
            cocok = [i for i in range(9) if i not in self.tas or not self.tas[i][0]]
        else:
            cocok = [i for i in sorted(self.tas) if i < 9 and self.tas[i][0] and kategori_barang(self.tas[i][0]) == jenis]
        if cocok and self.slot not in cocok:
            self.slot = cocok[0]
            self.pegang()

    def tiru_pintu(self, x, y, z, fx, fz):
        """Klik pintu / gerbang yang ada di depan (buka atau tutup)."""
        for maju in (1, 2):
            for dy in (0, 1):
                p = (x + maju * fx, y + dy, z + maju * fz)
                if self.blok(*p) in PINTU:
                    ex, ey, ez = self.kaki
                    self.hadap(p[0] + 0.5 - ex, p[1] + 0.5 - ey - MATA, p[2] + 0.5 - ez)
                    self.kirim(0x2C, zz(1) + uv(self.eid))
                    self.kirim(0x1E, uv(2) + uv(0) + uv(0) + zz(p[0]) + uv(p[1]) + zz(p[2]) + zz(1) + zz(self.slot)
                               + self.tas.get(self.slot, (0, UDARA))[1] + vec(ex, ey + MATA, ez) + vec(0.5, 0.5, 0.5))
                    return

    def tiru_makan(self):
        """Mulai memakai makanan, tunggu, lalu telan."""
        ex, ey, ez = self.kaki
        barang = self.tas.get(self.slot, (0, UDARA))[1]
        self.kirim(0x1E, uv(2) + uv(0) + uv(1) + zz(0) + uv(0) + zz(0) + zz(-1) + zz(self.slot) + barang
                   + vec(ex, ey + MATA, ez) + vec(0.0, 0.0, 0.0))
        self.kirim(0x1B, uv(self.eid) + bytes([57]) + zz(self.tas.get(self.slot, (0,))[0]))
        mulai = time.time()
        while time.time() - mulai < 1.7:
            yield
        self.kirim(0x1E, uv(4) + uv(0) + uv(1) + zz(self.slot) + barang + vec(ex, ey + MATA, ez))
        self.minta_tas()

    def tebang_rl(self):
        """Menebang dengan otak kayu hasil RL. Hanya batang pohon asli (berdaun) yang dilihatnya."""
        def kumpulkan():
            return {(x, y, z) for _, x, bawah, atas, z in self.cari_pohon()
                    for y in range(bawah, atas + 1) if not Lindung.kena(x, y, z)}

        def langkah(sel, a):
            return self.otak_langkah(sel[0], sel[1], sel[2], a)

        kayu = kumpulkan()
        yield
        if not kayu:
            self.chat("Saya tidak menemukan pohon." if self.chunk else "Saya belum menerima peta dunia.")
            return
        # masih jauh: jalan dulu ke dekat pohon dengan pencari jalan biasa
        sel = self.sel()
        dekat = min(kayu, key=lambda k: math.dist(k, sel))
        if math.dist(dekat, sel) > 7:
            jalan = self.cari_jalan(self.sekitar(*dekat, 3))
            yield
            if jalan:
                yield from self.susuri(jalan)
        self.chat("Saya tebang pakai otak kayu.")
        awal, dipukul, kosong = self.jumlah(KAYU), 0, 0
        for putaran in range(200):
            sel = self.sel()
            kayu = {k for k in kayu if self.blok(*k) in KAYU}
            if not any(math.dist(k, sel) < 12 for k in kayu):
                break
            skor = self.otak_kayu.skor(fitur_kayu(sel, kayu, langkah, self.bisa_berdiri))
            tujuan = [langkah(sel, a) for a in range(4)]
            sasaran = kayu_terjangkau(sel, kayu)
            boleh = [a for a in range(4) if tujuan[a]] + ([4] if sasaran else [])
            if not boleh:
                break
            a = boleh[undi([skor[i] for i in boleh], 0.5)]
            if a == 4:
                kapak = next((s for s in self.tas if s < 9 and self.tas[s][0] in KAPAK), None)
                if kapak is not None:
                    self.slot = kapak
                    self.pegang()
                self.hadap(sasaran[0] + 0.5 - self.kaki[0], sasaran[1] + 0.5 - self.kaki[1] - MATA,
                           sasaran[2] + 0.5 - self.kaki[2])
                yield from self.hancurkan(*sasaran)
                kayu.discard(sasaran)
                dipukul += 1
                for _ in range(8):                  # tunggu barangnya terpungut
                    yield
                self.minta_tas()
            else:
                yield from self.susuri([sel, tujuan[a]])
        for eid, b in list(self.barang_jatuh.items()):          # pungut yang tercecer
            if eid not in self.barang_jatuh or b[0] not in KAYU or math.dist(b[1:], self.kaki) > 8:
                continue
            petak = tuple(math.floor(v) for v in b[1:])
            ke = self.cari_jalan(self.sekitar(*petak, 1))
            if ke:
                yield from self.susuri(ke)
        self.minta_tas()
        for _ in range(10):
            yield
        self.chat("Selesai. %d batang dipukul, kayu di tas bertambah %d." % (dipukul, self.jumlah(KAYU) - awal))

    def tambang(self, x, y, z):
        """Hancurkan SATU blok alam. Blok buatan (rumahmu) tidak pernah disentuh."""
        nomor = self.blok(x, y, z)
        jenis = jenis_blok(nomor)
        if jenis not in (1, 2, 3, 4) or nomor == 7 or Lindung.kena(x, y, z):
            return
        cocok = ((257, 270, 274, 278, 285) if jenis == 2 else KAPAK if jenis == 3
                 else (256, 269, 273, 277, 284))
        alat = next((s for s in self.tas if s < 9 and self.tas[s][0] in cocok), None)
        if alat is not None:
            self.slot = alat
            self.pegang()
        lama = {1: 1.0, 2: 1.6 if alat is not None else 8.0, 3: 1.8 if alat is not None else 3.4, 4: 0.6}[jenis]
        posisi = zz(x) + uv(y) + zz(z)
        self.gali = posisi
        self.kirim(0x24, uv(self.eid) + zz(0) + posisi + zz(1))
        mulai = ayun = time.time()
        while time.time() - mulai < lama:
            if time.time() >= ayun:
                ayun = time.time() + 0.3
                self.kirim(0x2C, zz(1) + uv(self.eid))
            yield
        self.gali = None
        self.kirim(0x24, uv(self.eid) + zz(2) + posisi + zz(1))
        ex, ey, ez = self.kaki
        self.kirim(0x1E, uv(2) + uv(0) + uv(2) + posisi + zz(1) + zz(self.slot)
                   + self.tas.get(self.slot, (0, UDARA))[1] + vec(ex, ey + MATA, ez) + vec(0.5, 1.0, 0.5))
        self.ubah_blok(x, y, z, 0)
        self.minta_tas()

    def taruh(self, petak, nomor):
        """Pasang satu blok lewat perintah game (perlu Operator), hanya di tempat kosong."""
        x, y, z = petak
        if (not self.operator or self.tiru_pasang >= 64 or self.blok(x, y, z) != 0
                or self.blok(x, y - 1, z) in (0, None)
                or any(math.dist((x, y, z), pos) < 3 for n, pos in list(self.pemain.values()) if n != self.nama)):
            return
        nama = {4: "cobblestone", 5: "planks", 3: "dirt", 13: "gravel", 50: "torch"}[nomor]
        self.kirim(0x2C, zz(1) + uv(self.eid))
        self.perintah_game("setblock %d %d %d %s" % (x, y, z, nama), diam=True)
        self.ubah_blok(x, y, z, nomor)
        self.tiru_pasang += 1
        yield

    # ── hidup sendiri: tidak mengikuti siapa pun ──
    def mulai_hidup(self):
        self.batal()
        self.akhiri_sembunyi()
        self.mandiri = False
        for nama, atribut in (("otak_kegiatan.json", "kegiatan"), ("otak_kreasi.json", "kreasi")):
            try:
                setattr(self, atribut, getattr(self, atribut) or Otak.muat(nama))
            except (OSError, ValueError, KeyError) as e:
                print("(%s gagal dibaca: %r)" % (nama, e), flush=True)
        self.bebas, self.mode, self.mode_lama = True, "hidup", "hidup"
        self.rumah = self.sel()
        self.waktu_bangun = time.time() - 145           # bangunan pertama sebentar lagi
        self.info_izin, self.bahaya, self.sasaran = False, 0, None
        self.lari_rute.clear()
        self.minta_tas()
        self.chat("Saya mau hidup sendiri. Rumah saya mulai dari sini.")
        if not self.kreasi:
            self.chat("File otak_kreasi (.pth atau .json) tidak ada, jadi saya belum bisa merancang.")

    def jalani(self, dt):
        """Satu detak kehidupan: bahaya dulu, lalu kegiatan yang sedang berjalan, lalu pilih yang baru."""
        kini = time.time()
        self.dt = dt
        if kini - self.waktu_putus >= 1.5:
            self.waktu_putus = kini
            monster = [m for m in self.monster_dekat(list(self.kaki)) if m[0] < 8]
            lama, self.bahaya = self.bahaya, 0
            if monster:
                nekat = monster[0][1] != 33 and self.punya_pedang()
                self.bahaya = 1 if nekat else 2                 # 1 lawan, 2 lari
                if self.kegiatan:
                    lihat = self.mandiri_lihat(list(self.kaki))
                    skor = self.kegiatan.skor(lihat)
                    self.bahaya = 1 if skor[1] > skor[2] else 2
                if self.bahaya != lama:
                    nama = MONSTER.get(monster[0][1], "monster")
                    self.antre_chat.append("Ada %s, saya lawan!" % nama if self.bahaya == 1
                                           else "Ada %s! Saya menjauh." % nama)
                    if self.tugas:
                        self.batal()
        if self.bahaya == 1 and self.jaga(dt, list(self.kaki)):
            return
        if self.bahaya == 2 and self.lari(dt, list(self.rumah_titik())):
            return
        if not self.tugas:
            self.tugas = self.pilih_kesibukan()
        try:
            next(self.tugas)
        except StopIteration:
            self.tugas = None
            self.jejak.clear()

    def rumah_titik(self):
        return (self.rumah[0] + 0.5, self.rumah[1], self.rumah[2] + 0.5)

    def pilih_kesibukan(self):
        kini = time.time()
        if math.dist(self.kaki, self.rumah_titik()) > 48:       # habis mati / terlempar: pindah rumah
            self.rumah = self.sel()
        if self.kreasi and kini - self.waktu_bangun > 150:
            self.waktu_bangun = kini
            if self.operator:
                return self.bangun_kreasi()
            if not self.info_izin:
                self.info_izin = True
                self.chat("Saya ingin membangun, tapi harus Operator dan Activate Cheats menyala.")
        malam = 13000 <= (self.jam or 0) < 23000
        if malam and random.random() < 0.5:
            return self.istirahat("Sudah malam, saya istirahat di dekat rumah.")
        if not self.murni and self.jumlah(KAYU) < 32 and random.random() < 0.35:
            return self.tebang()
        if random.random() < 0.2:
            return self.istirahat("Saya santai sebentar.")
        return self.jelajah()

    def istirahat(self, ucapan):
        self.antre_chat.append(ucapan)
        if math.dist(self.kaki, self.rumah_titik()) > 4:
            jalan = self.cari_jalan(self.sekitar(*self.rumah))
            if jalan:
                yield from self.susuri(jalan)
        for i in range(120):                                    # sekitar 12 detik sambil menoleh
            if i % 30 == 0:
                self.yaw, self.pitch = random.uniform(0, 360), random.uniform(-10, 15)
            yield

    def jelajah(self):
        x, y, z = self.sel()
        for _ in range(8):
            sudut, jauh = random.uniform(0, 2 * math.pi), random.uniform(6, 14)
            tx, tz = int(x + math.cos(sudut) * jauh), int(z + math.sin(sudut) * jauh)
            if math.hypot(tx - self.rumah[0], tz - self.rumah[2]) > 30:
                tx, tz = self.rumah[0], self.rumah[2]
            petak = self.sekitar(tx, y, tz, 2)
            jalan = self.cari_jalan(petak, 2000) if petak else None
            yield
            if jalan:
                yield from self.susuri(jalan)
                break
        for _ in range(15):
            yield

    def cari_lahan(self):
        """Tanah datar 9x9 yang hanya berisi blok alam, jauh dari pemain dan bangunan sebelumnya."""
        cx, cy, cz = self.sel()
        calon = [(dx, dz) for dx in range(-24, 25, 3) for dz in range(-24, 25, 3)]
        calon.sort(key=lambda c: abs(math.hypot(*c) - 11))
        for dx, dz in calon:
            ox, oz = cx + dx, cz + dz
            tengah = (ox + 4.5, oz + 4.5)
            if any(math.hypot(tengah[0] - pos[0], tengah[1] - pos[2]) < 10
                   for n, pos in list(self.pemain.values()) if n not in NAMA_BOT):
                continue
            if any(abs(ox - a) < 11 and abs(oz - b) < 11 for a, b in Bot.LAHAN):
                continue
            g = next((y for y in range(cy + 6, cy - 8, -1)
                      if self.blok(ox + 4, y, oz + 4) not in TEMBUS | {None, 17, 18, 161, 162}), None)
            if g is None:
                continue
            if all(self.blok(ox + i, g, oz + k) in ALAMI - {0, 8, 9, 10, 11, 81}
                   and all(self.blok(ox + i, g + h, oz + k) in TEMBUS for h in range(1, 9))
                   for i in range(9) for k in range(-1, 9)):
                return ox, g, oz
        return None

    def bangun_kreasi(self):
        self.antre_chat.append("Saya dapat ide bangunan. Cari lahan dulu.")
        yield
        lahan = self.cari_lahan()
        desain = rancang_kreasi(self.kreasi)
        if not lahan or not desain:
            self.antre_chat.append("Belum ada tanah datar kosong di dekat sini.")
            yield from self.jelajah()
            self.waktu_bangun = time.time() - 120
            return
        ox, g, oz = lahan
        Bot.LAHAN.append((ox, oz))
        self.terbang = self.membangun = True
        self.aman_terbang(True)
        for _ in range(8):
            yield
        self.perintah_game("gamerule sendcommandfeedback false")
        try:
            gagal, pertama = self.gagal, True
            for y in range(8):
                for z in range(9):
                    x = 0
                    while x < 9:
                        bahan = desain.get((x, y, z))
                        if not bahan:
                            x += 1
                            continue
                        akhir = x
                        while akhir + 1 < 9 and desain.get((akhir + 1, y, z)) == bahan:
                            akhir += 1
                        # melayang di depan lahan, menghadap bagian yang dipasang
                        tuju = (ox + (x + akhir) / 2 + 0.5, g + y + 1.0, oz - 2.0)
                        while math.dist(self.kaki, tuju) > 3.0:          # cukup dekat, tidak perlu pas
                            f = min(1.0, 8 * self.dt / math.dist(self.kaki, tuju))
                            self.kaki = [a + (b - a) * f for a, b in zip(self.kaki, tuju)]
                            self.tanah = self.kaki[1]
                            yield
                        self.hadap(ox + (x + akhir) / 2 + 0.5 - self.kaki[0], g + y - self.kaki[1] - 1.1,
                                   oz + z + 0.5 - self.kaki[2])
                        self.kirim(0x2C, zz(1) + uv(self.eid))
                        self.perintah_game("fill %d %d %d %d %d %d %s %d" % (
                            ox + x, g + y, oz + z, ox + akhir, g + y, oz + z, bahan[0], bahan[1]), diam=True)
                        for i in range(x, akhir + 1):
                            for bot in Bot.SEMUA or [self]:
                                bot.ubah_blok(ox + i, g + y, oz + z, NOMOR_BLOK[bahan[0]])
                        for _ in range(2):
                            yield
                        if pertama:
                            pertama = False
                            for _ in range(12):
                                yield
                            if self.gagal > gagal:
                                self.antre_chat.append("Game menolak perintah bangun. Cek Cheats dan Operator.")
                                return
                        x = akhir + 1
            self.karya += 1
            self.antre_chat.append("Selesai! Ini bangunan karangan saya yang ke-%d." % self.karya)
        finally:                        # juga jalan kalau dihentikan di tengah
            self.membangun = False
            self.perintah_game("gamerule sendcommandfeedback true")
        turun = (ox + 4.5, g + 1.0, oz - 1.5)
        while math.dist(self.kaki, turun) > 0.1:
            f = min(1.0, 7 * self.dt / math.dist(self.kaki, turun))
            self.kaki = [a + (b - a) * f for a, b in zip(self.kaki, turun)]
            self.tanah = self.kaki[1]
            yield
        self.terbang = False
        self.aman_terbang(False)
        for _ in range(10):
            yield
        for k in range(8, 1, -1):               # mundur supaya seluruh bangunan masuk foto
            petak = self.sekitar(ox + 4, int(g) + 1, oz - k, 1)
            jalan = self.cari_jalan(petak, 1500) if petak else None
            if jalan:
                yield from self.susuri(jalan)
                break
        self.hadap(ox + 4.5 - self.kaki[0], g + 3.5 - self.kaki[1] - MATA, oz + 4.5 - self.kaki[2])
        self.foto(self.nama, depan=True)
        for _ in range(30):
            yield

    # ── sembunyi: melayang tak terlihat di atasmu, tetap bisa merekam ──
    def mulai_sembunyi(self):
        if not self.operator:
            self.chat("Untuk sembunyi saya harus Operator dan Activate Cheats menyala.")
            return False
        self.batal()
        self.mandiri = False
        self.sembunyi, self.turun = True, False
        self.minggir_rute.clear()
        self.susul_rute.clear()
        self.habis_minggir = False
        self.aman_terbang(True)         # kreatif selama melayang: tidak jatuh, tidak diserang
        self.perintah_game('effect "%s" invisibility 100000 1 true' % self.nama)
        return True

    def akhiri_sembunyi(self):
        if self.sembunyi:
            self.sembunyi, self.turun = False, True     # turun pelan-pelan dulu

    def layang(self, dt):
        """Terbang bertahap: lompatan jauh sekaligus ditolak game."""
        bos = self.pemain.get(self.bos)
        if not bos:
            return
        x, y, z = bos[1]
        tuju = [x, min(y + 24, 125.0) if self.sembunyi else y, z]
        jarak = math.dist(self.kaki, tuju)
        if jarak > 0.05:
            f = min(1.0, 9 * dt / jarak)
            self.kaki = [a + (b - a) * f for a, b in zip(self.kaki, tuju)]
        self.tanah = self.kaki[1]
        if self.sembunyi:
            self.pitch = 90.0
        elif jarak < 0.6:                               # sudah mendarat
            self.turun, self.pitch = False, 0.0
            self.perintah_game('effect "%s" clear' % self.nama)
            self.aman_terbang(False)
            self.jejak.clear()

    def intai_otomatis(self):
        """Dijalankan sekali kalau bot dibuka dengan kata 'intai'."""
        if not self.siap or self.bos not in self.pemain:
            return
        self.intai_sejak = self.intai_sejak or time.time()
        if not self.operator and time.time() - self.intai_sejak < 10:
            return                      # tunggu izin operator sebentar
        self.intai_siap = True
        self.mulai_sembunyi()
        self.rekam_perintah("rekam nyala")

    # ── beri jalan: jangan menghalangi pintu ──
    def susur_rute(self, rute, dt, laju):
        sisa = laju * dt
        while sisa > 0 and rute:
            c = rute[0]
            tuju = (c[0] + 0.5, c[1], c[2] + 0.5)
            jarak = math.dist(self.kaki, tuju)
            if jarak > 3:                       # posisi sudah berubah: rute basi
                rute.clear()
                return
            if math.hypot(tuju[0] - self.kaki[0], tuju[2] - self.kaki[2]) > 0.05:
                self.hadap(tuju[0] - self.kaki[0], 0, tuju[2] - self.kaki[2])
            if jarak <= sisa:
                sisa -= jarak
                self.kaki = list(tuju)
                rute.popleft()
            else:
                self.kaki = [a + (b - a) * sisa / jarak for a, b in zip(self.kaki, tuju)]
                sisa = 0

    def cari_minggir(self, bos):
        """Jalan ke tempat yang agak jauh darimu dan tidak di depan arah jalanmu."""
        x, y, z = self.sel()
        ya = math.radians(self.yaw_bos)
        depan = (-math.sin(ya), math.cos(ya))
        petak_kamu = (math.floor(bos[0]), math.floor(bos[2]))

        def nilai(c):
            dx, dz = c[0] + 0.5 - bos[0], c[2] + 0.5 - bos[2]
            maju = dx * depan[0] + dz * depan[1]
            samping = abs(dx * depan[1] - dz * depan[0])
            halangi = 4 if maju > 0 and samping < 1.2 else 0      # masih di jalurmu
            return (min(math.hypot(dx, dz), 3.5) + min(samping, 2) - halangi
                    - 0.25 * math.dist(c, (x, y, z)))

        for c in sorted(self.sekitar(x, y, z, 4), key=nilai, reverse=True)[:8]:
            jalan = self.cari_jalan({c}, 600)
            if jalan:
                return jalan
        return []

    def beri_jalan(self, dt, paksa=False):
        """True = sedang memberi jalan, gerakan lain ditunda."""
        bos = self.pemain.get(self.bos)
        if not bos or self.murni:
            return False
        bos = bos[1]
        kini = time.time()
        datar = math.hypot(bos[0] - self.kaki[0], bos[2] - self.kaki[2])
        mepet = datar < 1.3 and abs(bos[1] - self.kaki[1]) < 2
        if not self.minggir_rute and (paksa or (mepet and kini > self.minggir_jeda)):
            self.minggir_jeda = kini + 0.7
            self.minggir_rute.extend(self.cari_minggir(bos))
            if self.minggir_rute:
                self.susul_rute.clear()
                self.otak_lupa()
                self.habis_minggir = True
        if self.minggir_rute:
            self.susur_rute(self.minggir_rute, dt, 5.6)
            self.minggir_sampai = kini + 3
            return True
        if not self.habis_minggir:
            return False
        if self.mode == "diam":
            self.habis_minggir = False
            return False
        if datar < 3.5 and kini < self.minggir_sampai:
            return True                          # tunggu kamu lewat
        if not self.susul_rute:                  # susul lewat jalan yang benar, bukan menembus dinding
            sel = (math.floor(bos[0]), math.floor(bos[1] + 0.2), math.floor(bos[2]))
            self.susul_rute.extend(self.cari_jalan(self.sekitar(*sel), 3000) or [])
        if self.susul_rute:
            self.susur_rute(self.susul_rute, dt, 4.3)
            if self.susul_rute:
                return True
        self.habis_minggir = False
        self.jejak.clear()
        self.catat_jejak(bos)
        return False

    # ── foto ──
    def data_blok(self, x, y, z):
        if (x, y, z) in self.meta_ubah:
            return self.meta_ubah[(x, y, z)]
        meta = self.meta.get((x >> 4, z >> 4))
        if meta is None or not 0 <= y >> 4 < len(meta):
            return 0
        i = (x & 15) << 8 | (z & 15) << 4 | (y & 15)
        return meta[y >> 4][i >> 1] >> (4 * (i & 1)) & 15

    def foto(self, siapa, depan=False):
        """Gambar apa yang ada di depan mata bot, simpan PNG. Biasanya menoleh ke peminta dulu."""
        if self.memotret:
            self.chat("Sabar, foto sebelumnya belum selesai.")
            return
        mata = (self.kaki[0], self.kaki[1] + MATA, self.kaki[2])
        if not depan:
            for nama, pos in list(self.pemain.values()):
                if nama == siapa:
                    self.hadap(pos[0] - mata[0], pos[1] + 1.0 - mata[1], pos[2] - mata[2])
        benda = [(list(pos), None, self.arah.get(eid, 0.0)) for eid, (_, pos) in list(self.pemain.items())]
        benda += [(m[1:4], m[0]) for m in list(self.mob.values())]
        # apa saja yang masuk pandangan (untuk dilaporkan lewat chat)
        ya = math.radians(self.yaw)
        lihat = {}
        daftar = [(n, pos) for n, pos in list(self.pemain.values()) if n != self.nama]
        daftar += [(NAMA_MOB.get(m[0], "makhluk"), m[1:4]) for m in list(self.mob.values())]
        for nama, pos in daftar:
            dx, dz = pos[0] - mata[0], pos[2] - mata[2]
            jarak = math.hypot(dx, dz)
            if 0 < jarak < 32 and (-math.sin(ya) * dx + math.cos(ya) * dz) / jarak > 0.55:
                lihat[nama] = lihat.get(nama, 0) + 1
        self.memotret = True
        self.chat("Cekrek! Tunggu sebentar.")
        yaw, pitch = self.yaw, self.pitch
        cuaca = 2 if self.cuaca[1] else 1 if self.cuaca[0] else 0

        def kerja():
            try:
                mulai = time.time()
                baris = gambar_pandangan(mata, yaw, pitch, self.blok, self.data_blok, benda, self.jam or 0, cuaca)
                nama = "foto_%s_%s.png" % (self.nama, time.strftime("%H%M%S"))
                folder = "/sdcard/Download"
                berkas = os.path.join(folder if os.access(folder, os.W_OK) else os.path.expanduser("~"), nama)
                tulis_png(berkas, FOTO_LEBAR, FOTO_TINGGI, baris, FOTO_BESAR)
                pindai = shutil.which("termux-media-scan")
                if pindai:
                    subprocess.Popen([pindai, berkas], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
                print("(Foto tersimpan: %s, %.1f detik)" % (berkas, time.time() - mulai), flush=True)
                isi = ", ".join(n if j == 1 else "%d %s" % (j, n) for n, j in lihat.items())
                self.antre_chat.append("Foto tersimpan: " + nama + (". Saya lihat: " + isi if isi else ""))
            except Exception as e:
                print("(Foto gagal: %r)" % e, flush=True)
                self.antre_chat.append("Foto gagal, cek Termux.")
            finally:
                self.memotret = False

        threading.Thread(target=kerja, daemon=True).start()

    # ── gerak ──
    def hadap(self, dx, dy, dz):
        if math.hypot(dx, dz) > 0.2:
            self.yaw = math.degrees(math.atan2(-dx, dz)) % 360
            self.pitch = -math.degrees(math.atan2(dy, math.hypot(dx, dz)))

    def awas(self, bos):
        """Peringatkan lewat chat kalau ada monster dekat pemain."""
        if self.wanita and any(b is not self and b.mode == "jaga" for b in Bot.SEMUA):
            return
        if time.time() - self.waktu_awas < 4:
            return
        for eid, (jenis, x, y, z) in self.mob.items():
            dx, dz = x - bos[0], z - bos[2]
            if (jenis in MONSTER and eid not in self.diingatkan
                    and math.hypot(dx, dz) < 8 and abs(y - bos[1]) < 4):
                beda = (math.degrees(math.atan2(-dx, dz)) - self.yaw_bos + 180) % 360 - 180
                arah = ("di depan" if abs(beda) < 45 else "di belakang" if abs(beda) > 135
                        else "di kanan" if beda > 0 else "di kiri")
                self.diingatkan.add(eid)
                self.waktu_awas = time.time()
                self.chat(f"Awas, ada {MONSTER[jenis]} {arah} kamu!")
                return

    def cari_sasaran(self, bos):
        kini = time.time()
        calon = [(math.hypot(x - bos[0], z - bos[2]), eid)
                 for eid, (jenis, x, y, z) in self.mob.items()
                 if jenis in MONSTER and abs(y - bos[1]) < 4 and self.abaikan.get(eid, 0) < kini]
        calon = [c for c in calon if c[0] < 8]
        return min(calon)[1] if calon else None

    def punya_pedang(self):
        return any(nomor in PEDANG for nomor, _ in self.tas.values())

    def dekati(self, dt, tujuan):
        """Jalan lurus ke satu titik dekat (monster atau barang)."""
        jarak = math.dist(self.kaki, tujuan)
        if jarak > 0.05:
            langkah = min(1.0, 5.0 * dt / jarak)
            self.kaki = [a + (b - a) * langkah for a, b in zip(self.kaki, tujuan)]

    def ambil_pedang(self, dt, bos):
        """Pungut pedang yang tergeletak kalau bot tidak punya. True = sedang ke sana."""
        kini = time.time()
        sibuk = any(j in MONSTER and math.dist((x, y, z), bos) < 4 for j, x, y, z in self.mob.values())
        calon = [(math.dist(self.kaki, b[1:]), eid) for eid, b in self.barang_jatuh.items()
                 if b[0] in PEDANG and math.dist(b[1:], bos) < 24 and self.abaikan.get(eid, 0) < kini]
        if self.punya_pedang() or not calon or (self.mode == "jaga" and sibuk):
            if self.incar is not None:
                self.incar = None
                self.jejak.clear()
                self.catat_jejak(bos)
            return False
        eid = min(calon)[1]
        if eid != self.incar:
            self.incar, self.waktu_incar = eid, kini
            print("(Mengambil pedang di tanah.)", flush=True)
        x, y, z = self.barang_jatuh[eid][1:]
        self.hadap(x - self.kaki[0], y - self.kaki[1] - 1.6, z - self.kaki[2])
        self.dekati(dt, [x, math.floor(y), z])
        if kini - self.waktu_incar > 8:         # tidak terambil
            self.abaikan[eid] = kini + 30
        return True

    def jaga(self, dt, bos):
        """Serang monster dekat pemain. False = tidak ada, ikuti seperti biasa."""
        if not self.bebas:
            self.awas(bos)
        kini = time.time()
        lama = self.sasaran
        baru = self.cari_sasaran(bos)
        if lama not in self.mob or math.hypot(self.mob[lama][1] - bos[0], self.mob[lama][3] - bos[2]) > 11 \
                or self.abaikan.get(lama, 0) > kini:
            self.sasaran, self.waktu_kejar = baru, kini
        if self.sasaran is None:
            if lama is not None:                # selesai: kembali ke pemain
                self.jejak.clear()
                self.catat_jejak(bos)
            return False
        _, x, y, z = self.mob[self.sasaran]
        dx, dy, dz = x - self.kaki[0], y - self.kaki[1], z - self.kaki[2]
        datar = math.hypot(dx, dz)
        if datar > 2.2 or abs(dy) > 1.5:
            self.dekati(dt, (x, y, z))
        self.hadap(dx, dy, dz)
        if datar <= 3.2 and abs(dy) <= 2.5:
            if kini - self.waktu_pukul >= 0.6:
                self.waktu_pukul = self.waktu_kejar = kini
                self.pukul(self.sasaran)
        if kini - self.waktu_kejar > 8:         # tidak terjangkau
            self.abaikan[self.sasaran] = kini + 20
        return True

    # ── dunia ──
    def blok(self, x, y, z):
        """ID blok, atau None kalau daerah itu belum dikirim game."""
        sub = self.chunk.get((x >> 4, z >> 4))
        if sub is None or y < 0:
            return None
        if y >> 4 >= len(sub):
            return 0
        return sub[y >> 4][(x & 15) << 8 | (z & 15) << 4 | (y & 15)]

    def ubah_blok(self, x, y, z, nomor):
        sub = self.chunk.get((x >> 4, z >> 4))
        if sub is None or y < 0 or y > 255:
            return
        while y >> 4 >= len(sub):
            sub.append(bytearray(4096))
        sub[y >> 4][(x & 15) << 8 | (z & 15) << 4 | (y & 15)] = nomor & 0xFF

    def bisa_berdiri(self, x, y, z):
        bawah = self.blok(x, y - 1, z)
        return (self.blok(x, y, z) in TEMBUS and self.blok(x, y + 1, z) in TEMBUS
                and bawah is not None and bawah not in TEMBUS and bawah not in BAHAYA)

    def sel(self):
        return tuple(math.floor(v) for v in (self.kaki[0], self.kaki[1] + 0.2, self.kaki[2]))

    def cari_jalan(self, tujuan, batas=6000):
        """A* ke salah satu sel tujuan. Hasil: daftar sel, atau None."""
        if not tujuan:
            return None
        awal = self.sel()
        tx, ty, tz = next(iter(tujuan))
        kira = lambda c: abs(c[0] - tx) + abs(c[2] - tz) + abs(c[1] - ty) * 0.5
        antre, asal, biaya = [(kira(awal), 0, awal)], {awal: None}, {awal: 0}
        while antre and len(asal) < batas:
            _, g, c = heapq.heappop(antre)
            if c in tujuan:
                jalan = []
                while c != awal:
                    jalan.append(c)
                    c = asal[c]
                return jalan[::-1]
            x, y, z = c
            for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                for dy in (0, 1, -1, -2, -3):
                    n = (x + dx, y + dy, z + dz)
                    if not self.bisa_berdiri(*n):
                        continue
                    if dy > 0 and self.blok(x, y + 2, z) not in TEMBUS:
                        continue
                    if dy < 0 and self.blok(n[0], y + 1, n[2]) not in TEMBUS:
                        continue
                    ng = g + 1 + abs(dy) * 0.3
                    if ng < biaya.get(n, 1e9):
                        biaya[n], asal[n] = ng, c
                        heapq.heappush(antre, (ng + kira(n), ng, n))
                    break
        return None

    def susuri(self, jalan):
        for x, y, z in jalan:
            tuju = (x + 0.5, y, z + 0.5)
            while math.dist(self.kaki, tuju) > 0.05:
                self.hadap(tuju[0] - self.kaki[0], 0, tuju[2] - self.kaki[2])
                jarak = math.dist(self.kaki, tuju)
                f = min(1.0, 4.3 * self.dt / jarak)
                self.kaki = [a + (b - a) * f for a, b in zip(self.kaki, tuju)]
                yield

    def sekitar(self, x, y, z, jauh=2):
        return {(x + dx, y + dy, z + dz)
                for dx in range(-jauh, jauh + 1) for dz in range(-jauh, jauh + 1)
                for dy in (-1, 0, 1)
                if abs(dx) + abs(dz) <= jauh + 1 and self.bisa_berdiri(x + dx, y + dy, z + dz)}

    # ── tebang kayu ──
    def cari_pohon(self, pusat=None):
        """Batang yang berdaun (supaya rumah dari kayu tidak ikut ditebang)."""
        bx, by, bz = (math.floor(v) for v in pusat) if pusat else self.sel()
        hasil = []
        for x in range(bx - 32, bx + 33):
            for z in range(bz - 32, bz + 33):
                if (x >> 4, z >> 4) not in self.chunk:
                    continue
                for y in range(max(by - 8, 1), by + 12):
                    if self.blok(x, y, z) not in KAYU or self.blok(x, y - 1, z) in KAYU | TEMBUS:
                        continue
                    atas = y
                    while self.blok(x, atas + 1, z) in KAYU:
                        atas += 1
                    daun = sum(self.blok(x + dx, atas + dy, z + dz) in DAUN
                               for dx in (-1, 0, 1) for dz in (-1, 0, 1) for dy in (0, 1))
                    if daun >= 3:
                        hasil.append((math.dist((x, y, z), (bx, by, bz)), x, y, atas, z))
        return sorted(hasil)

    def tebang(self):
        pohon = [p for p in self.cari_pohon() if Bot.KLAIM.get((p[1], p[4]), self.nama) == self.nama]
        print(f"(Peta: {len(self.chunk)} potongan, pohon terlihat: {len(pohon)})", flush=True)
        jalan = None
        for _, x, y, atas, z in pohon[:6]:
            jalan = self.cari_jalan(self.sekitar(x, y, z))
            yield
            if jalan is not None:
                Bot.KLAIM[(x, z)] = self.nama
                break
        if jalan is None:
            self.chat("Saya tidak menemukan pohon yang bisa dijangkau." if self.chunk
                      else "Saya belum menerima peta dunia.")
        else:
            self.chat("Ada pohon, saya tebang ya.")
            awal = self.jumlah(KAYU)
            yield from self.susuri(jalan)
            kapak = next((s for s in self.tas if s < 9 and self.tas[s][0] in KAPAK), None)
            if kapak is None:                   # pakai slot kosong, pedang jangan aus
                kapak = next((s for s in range(9) if not self.tas.get(s, (0,))[0]), self.slot)
            self.slot = kapak
            self.pegang()
            for tinggi in range(y, atas + 1):
                if math.dist((self.kaki[0], self.kaki[1] + MATA, self.kaki[2]),
                             (x + 0.5, tinggi + 0.5, z + 0.5)) > 5.5:
                    break
                yield from self.hancurkan(x, tinggi, z)
            # pungut hasilnya
            for _ in range(40):
                yield
            for eid, b in list(self.barang_jatuh.items()):
                if eid not in self.barang_jatuh or b[0] not in KAYU or math.dist(b[1:], (x, y, z)) > 8:
                    continue
                sel = tuple(math.floor(v) for v in b[1:])
                ke = self.cari_jalan(self.sekitar(sel[0], sel[1], sel[2], 0) or self.sekitar(*sel, 1))
                if ke:
                    yield from self.susuri(ke)
                batas = time.time() + 2.5
                while eid in self.barang_jatuh and time.time() < batas:
                    self.dekati(self.dt, self.barang_jatuh[eid][1:])
                    yield
            self.minta_tas()
            for _ in range(10):
                yield
            dapat = self.jumlah(KAYU) - awal
            self.chat(f"Selesai. Dapat {dapat} kayu, total {self.jumlah(KAYU)}." if dapat > 0
                      else "Sudah saya pukul, tapi belum dapat kayunya.")
        # kembali ke pemain
        orang = self.pemain.get(self.bos)
        if orang and not self.bebas:
            sel = tuple(math.floor(v) for v in orang[1])
            ke = self.cari_jalan(self.sekitar(*sel))
            if ke:
                yield from self.susuri(ke)

    def hancurkan(self, x, y, z):
        if self.blok(x, y, z) not in KAYU:
            return
        lama = KAPAK.get(self.tas.get(self.slot, (0,))[0], 3.0) + 0.35
        posisi = zz(x) + uv(y) + zz(z)
        self.gali = posisi
        self.kirim(0x24, uv(self.eid) + zz(0) + posisi + zz(1))      # mulai memukul
        mulai = ayun = time.time()
        while time.time() - mulai < lama:
            self.hadap(x + 0.5 - self.kaki[0], y + 0.5 - self.kaki[1] - MATA, z + 0.5 - self.kaki[2])
            if time.time() >= ayun:
                ayun = time.time() + 0.3
                self.kirim(0x2C, zz(1) + uv(self.eid))
            yield
        self.gali = None
        self.kirim(0x24, uv(self.eid) + zz(2) + posisi + zz(1))      # selesai
        ex, ey, ez = self.kaki
        self.kirim(0x1E, uv(2) + uv(0) + uv(2) + posisi + zz(1) + zz(self.slot)
                   + self.tas.get(self.slot, (0, UDARA))[1] + vec(ex, ey + MATA, ez) + vec(0.5, 1.0, 0.5))
        self.ubah_blok(x, y, z, 0)
        self.minta_tas()
        for _ in range(3):
            yield
        if self.blok(x, y, z) in KAYU:
            print("(Game menolak: kayunya masih ada.)", flush=True)

    def lepas_klaim(self):
        for kunci, nama in list(Bot.KLAIM.items()):
            if nama == self.nama:
                Bot.KLAIM.pop(kunci, None)

    def batal(self):
        if not self.tugas:
            return
        if self.gali:
            self.kirim(0x24, uv(self.eid) + zz(1) + self.gali + zz(1))
            self.gali = None
        tugas, self.tugas = self.tugas, None
        tugas.close()
        self.terbang = self.tinggal = False
        self.aman_terbang(False)
        self.selesai_tugas()

    def selesai_tugas(self):
        self.lepas_klaim()
        self.mode = self.mode_lama
        self.jejak.clear()
        if self.bos in self.pemain:
            self.catat_jejak(self.pemain[self.bos][1])

    def bergerak(self, dt):
        self.racik_urus()
        if self.rekaman and not self.wanita:
            self.rinci_amati()
        if Bot.INTAI and not self.wanita and not self.intai_siap:
            self.intai_otomatis()
        if self.sembunyi or self.turun:
            if self.rekaman and not self.wanita:
                self.contoh_amati()
            self.layang(dt)
            return
        if self.rekaman and not self.wanita:
            self.contoh_amati()
        if self.mandiri and self.bos in self.pemain:
            self.mandiri_putuskan(self.pemain[self.bos][1])
        # Ibu Negara ikut pindah begitu istana selesai
        if self.wanita and Bot.ISTANA_JADI > self.sudah_pindah and self.mode != "diam":
            self.sudah_pindah = Bot.ISTANA_JADI
            self.istana = self.muat_istana()
            if self.istana:
                self.batal()
                self.chat("Istananya sudah jadi? Saya ikut pindah.")
                self.mulai_tugas(self.pulang())
        if self.meniru:
            if not (self.tugas or self.sasaran) and self.beri_jalan(dt):
                return
            self.jalani_tiru(dt)
            return
        if self.bebas:
            if not (self.sasaran or self.terbang) and self.beri_jalan(dt):
                return
            self.jalani(dt)
            return
        if self.tugas:
            self.dt = dt
            try:
                next(self.tugas)
            except StopIteration:
                self.tugas = None
                self.selesai_tugas()
                self.minta_tas()
            return
        if not (self.sasaran or self.terbang) and self.beri_jalan(dt):
            return
        orang = self.pemain.get(self.bos)
        if self.mode in ("ikuti", "jaga") and orang:
            if math.dist(self.kaki, orang[1]) > 30:        # bos jauh sekali / habis mati
                self.kaki = list(orang[1])
                self.jejak.clear()
            if self.ambil_pedang(dt, orang[1]):
                return
            if self.mode == "jaga" and self.jaga(dt, orang[1]):
                return
            if self.mandiri and self.pilihan == 1 and self.jaga(dt, orang[1]):
                return
            if self.mandiri and self.pilihan == 2 and self.lari(dt, orang[1]):
                return
        if self.mode in ("ikuti", "jaga") and orang and not (self.mandiri and self.pilihan == 4):
            tuju = orang[1]
            datar = math.hypot(tuju[0] - self.kaki[0], tuju[2] - self.kaki[2])
            beda = abs(tuju[1] - self.kaki[1])
            if math.dist(self.kaki, tuju) > 30:            # bos teleport / jauh sekali
                self.kaki = list(tuju)
                self.jejak.clear()
            elif datar > self.jarak or beda > 2.5:
                if self.otak_aktif and self.otak_gerak(dt, tuju):
                    return
                # tapaki jejak bos, jadi tidak menembus dinding atau gunung
                sisa = (6.5 if datar > 8 else 4.3) * dt
                while sisa > 0 and self.jejak:
                    t = self.jejak[0]
                    jarak = math.dist(self.kaki, t)
                    if jarak <= sisa:
                        sisa -= jarak
                        self.kaki = self.jejak.popleft()
                    else:
                        self.kaki = [a + (b - a) * sisa / jarak for a, b in zip(self.kaki, t)]
                        sisa = 0
                    hadap = (t[0] - self.kaki[0], t[2] - self.kaki[2])
                    if math.hypot(*hadap) > 0.05:
                        self.yaw = math.degrees(math.atan2(-hadap[0], hadap[1])) % 360
                        self.pitch = 0.0
                return
        if orang:                                          # diam: tatap pemain
            dx, dy, dz = (b - a for a, b in zip(self.kaki, orang[1]))
            if math.hypot(dx, dz) > 0.2:
                self.yaw = math.degrees(math.atan2(-dx, dz)) % 360
                self.pitch = -math.degrees(math.atan2(dy, math.hypot(dx, dz)))

    def kirim_posisi(self):
        x, y, z = self.kaki
        # saat terbang tetap dilaporkan "di tanah", supaya game tidak menghitung jatuh
        di_tanah = True
        if self.lompat_mulai:
            t = time.time() - self.lompat_mulai
            if t < 0.6:
                y += 4 * 1.2 * (t / 0.6) * (1 - t / 0.6)
                di_tanah = False
            else:
                self.lompat_mulai = 0
        data = (vec(x, y + MATA, z) + struct.pack("<fff", self.pitch, self.yaw, self.yaw)
                + b"\x00" + bytes([di_tanah]) + uv(0))
        kini = time.time()
        if data != self.terkirim or kini - self.waktu_kirim > 1:
            self.terkirim, self.waktu_kirim = data, kini
            self.kirim(0x13, uv(self.eid) + data)

    def jalan(self, berhenti_semua=None):
        print(f"SteveAI 1.2.0 versi {VERSI}. Menunggu dunia dibuka di Minecraft...", flush=True)
        self.net.buka()
        detak = ping = putaran = time.time()
        diperingatkan = False
        while not (berhenti_semua and berhenti_semua.is_set()):
            kini = time.time()
            if kini - putaran > 5:
                print("(Termux sempat dibekukan Android %d detik. Jalankan 'termux-wake-lock' dulu.)"
                      % (kini - putaran), flush=True)
                self.net.terakhir = kini
            putaran = kini
            self.net.terima(0.02)
            while self.net.masuk:
                self.proses(self.net.masuk.popleft())
                if self.net.masuk:
                    self.net.terima(0.0005)        # tetap ACK saat sibuk
            self.net.ulangi()
            kini = time.time()
            if self.mulai_game and not self.siap and kini - self.mulai_game > 25:
                self.masuk_dunia()
            if self.siap and self.mode == "jaga" and kini - self.waktu_tas > 3:
                self.minta_tas()
            if self.antre_chat and kini - self.waktu_chat > 1.2:
                self.waktu_chat = kini
                self.chat(self.antre_chat.popleft())
            if self.jawab_pedang and kini > self.jawab_pedang:
                self.jawab_pedang = 0
                nomor = self.tas.get(self.slot, (0, UDARA))[0]
                self.chat("Saya pegang pedang " + PEDANG[nomor][0] + "." if nomor in PEDANG
                          else "Saya pakai tangan. Buang pedang di dekat saya.")
            if self.siap and kini - detak >= 0.1:
                self.bergerak(min(kini - detak, 0.3))
                self.kirim_posisi()
                detak = kini
            if kini - ping > 4:
                self.net.kirim(b"\x00" + struct.pack(">Q", int(kini * 1000)))
                ping = kini
            diam = kini - self.net.terakhir
            if diam < 3:
                diperingatkan = False
            elif diam > 8 and not diperingatkan:
                diperingatkan = True
                print("Game diam. Kalau kamu sedang membuka Termux, game-nya berhenti: kembali ke game.",
                      flush=True)
            if diam > 45:
                raise ConnectionError("game tidak merespons %d detik" % diam)


def jalankan(host, nama, berhenti):
    """Satu bot: sambung, main, sambung lagi kalau putus."""
    while not berhenti.is_set():
        bot = Bot(host, nama=nama)
        Bot.SEMUA.append(bot)
        try:
            bot.jalan(berhenti)
        except KeyboardInterrupt:
            berhenti.set()
        except (ConnectionError, zlib.error) as e:
            print(f"{nama} terputus: {e}\nMenyambung lagi... (Ctrl+C untuk berhenti)", flush=True)
        finally:
            bot.net.kirim(b"\x15")
            bot.lepas_klaim()
            Bot.SEMUA.remove(bot)
        try:
            berhenti.wait(3)
        except KeyboardInterrupt:
            berhenti.set()


if __name__ == "__main__":
    pilihan = sys.argv[1:]
    satu = "satu" in pilihan                  # python file.py satu  -> SteveAI saja
    if "intai" in pilihan:                    # python file.py intai -> sembunyi, langsung merekam
        Bot.INTAI = satu = True
    pilihan = [a for a in pilihan if a not in ("satu", "intai")]
    host = pilihan[0] if pilihan else "127.0.0.1"
    berhenti = threading.Event()
    if not satu:
        def susul():
            time.sleep(4)                     # biar Presiden masuk duluan
            jalankan(host, NAMA_WANITA, berhenti)
        threading.Thread(target=susul, daemon=True).start()
    try:
        jalankan(host, NAMA, berhenti)
    except KeyboardInterrupt:
        pass
    berhenti.set()
    for bot in list(Bot.SEMUA):
        bot.net.kirim(b"\x15")
    print("\nBot keluar.")
