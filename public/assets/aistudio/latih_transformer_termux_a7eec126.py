"""Latih otak tiru SteveAI (Transformer) di Termux. Kode latihnya sama dengan notebook Colab.
Jalankan: python latih_transformer_termux.py
Hasil: otak_tiru_transformer.pth di FOLDER_HASIL
"""

# GANTI sesuai folder di HP (isinya file rekaman_*.jsonl, boleh di dalam subfolder)
FOLDER_DATA  = "/sdcard/Download/SteveAI/rekaman"
FOLDER_HASIL = "/sdcard/Download/SteveAI/hasil"

UKURAN = "kecil"   # "besar" = sekitar 5 MB, "kecil" = sekitar 0,6 MB (coba juga, saat data sedikit sering lebih baik)

# RL: rekaman baru (bot v33) memberi reward saat kamu menebang kayu
BOBOT_REWARD = 2.0   # 0 = tanpa RL; 2 = langkah menuju kayu dihitung sampai 3x lipat
GAMMA = 0.9          # seberapa cepat reward mengecil ke langkah sebelumnya
PANDANGAN_LUAS = False   # True = pakai pandangan luas (di uji terakhir membuatnya jarang menambang)


import base64, math, zlib
TEMBUS = {0, 66, 68, 69, 6, 70, 72, 75, 76, 141, 142, 77, 78, 83, 31, 32, 37, 38, 39, 40, 104, 105, 171, 106, 175, 50, 244, 59, 63}
MONSTER = {32: 'zombie', 33: 'creeper', 34: 'skeleton', 35: 'laba-laba', 37: 'slime', 39: 'silverfish', 40: 'laba-laba gua', 44: 'zombie desa', 45: 'penyihir', 46: 'stray', 47: 'husk', 48: 'wither skeleton'}
PEDANG = {276: ('berlian', 4), 267: ('besi', 3), 272: ('batu', 2), 268: ('kayu', 1), 283: ('emas', 1)}
TIRU_AKSI = ('diam', 'maju', 'mundur', 'kiri', 'kanan', 'tambang', 'pasang', 'pukul', 'racik', 'lompat', 'lari', 'pelan', 'ganti', 'pintu', 'makan')
TIRU_BAHAN = (4, 5, 3, 13, 50)
TUJUAN = ('tebang', 'tambang', 'bangun', 'pulang', 'lawan', 'jelajah', 'istirahat')
_BATU = {1, 129, 7, 73, 74, 14, 15, 16, 49, 21, 87, 56}
_TANAH = {2, 3, 198, 12, 13, 110, 80, 82, 243, 60}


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

# ── baca semua rekaman ──
import glob, hashlib, json, os
import numpy as np

def tebak_tujuan(saat, kejadian, aksi, i, k, rumah):
    """Rekaman tanpa tujuan tertulis: tujuan disimpulkan dari apa yang kamu lakukan 10 detik sesudahnya."""
    a = saat[i]
    akhir = i
    while akhir + 1 < len(saat) and saat[akhir + 1]["w"] - a["w"] <= 10:
        akhir += 1
    nanti = []
    while k < len(kejadian) and kejadian[k]["w"] <= a["w"] + 10:
        nanti.append(kejadian[k]); k += 1
    if 7 in aksi[i:akhir + 1]:
        return "lawan"
    if any(d["t"] == "pasang" for d in nanti):
        return "bangun"
    if nanti:
        kayu = sum(d["blok"] in (17, 162) for d in nanti)
        return "tebang" if kayu * 2 >= len(nanti) else "tambang"
    b = saat[akhir]
    jauh = lambda d: math.hypot(d["p"][0] - rumah[0], d["p"][2] - rumah[1]) if rumah else 0
    pindah = math.hypot(b["p"][0] - a["p"][0], b["p"][2] - a["p"][2])
    if rumah and jauh(a) > 6 and jauh(a) - jauh(b) >= 3:
        return "pulang"
    return "jelajah" if pindah >= 5 else "istirahat" if pindah < 1.5 else None


def baca(nama):
    """Satu rekaman -> daftar potongan utuh: (fitur, label)."""
    saat, kejadian, racik, makan, pintu = [], [], [], [], []
    for baris in open(nama):
        try:
            d = json.loads(baris)
        except ValueError:
            continue
        if d["t"] == "saat":
            saat.append(d)
        elif d["t"] in ("pasang", "hancur"):
            kejadian.append(d)
        elif d["t"] == "makan":
            makan.append(d["w"])
        elif d["t"] == "pintu":
            pintu.append(d["w"])
        elif d["t"] == "racik":
            racik.append(d["w"])
    kejadian.sort(key=lambda d: d["w"])
    hadiah = [(d["w"], d["reward"]) for d in kejadian if d.get("reward")]    # RL: kayu yang kamu tebang
    pasang = [d["di"] for d in kejadian if d["t"] == "pasang"]
    rumah_tebakan = (float(np.median([p[0] for p in pasang])), float(np.median([p[2] for p in pasang]))) if len(pasang) >= 10 else None

    # 1) tindakan tiap cuplikan
    aksi, belok, tinggi, bahan, jalan, k, barang = [], [], [], [], [], 0, []
    for i, a in enumerate(saat):
        b = saat[i + 1] if i + 1 < len(saat) else a
        while k < len(kejadian) and kejadian[k]["w"] <= a["w"]:
            k += 1
        dekat, j = [], k
        while j < len(kejadian) and kejadian[j]["w"] <= a["w"] + 1.2:
            dekat.append(kejadian[j]); j += 1
        (fx, fz), (rx, rz) = kuadran(a["yaw"])
        dx, dz = b["p"][0] - a["p"][0], b["p"][2] - a["p"][2]
        putar = (b["yaw"] - a["yaw"] + 180) % 360 - 180
        musuh = any(m[3] in MONSTER and math.hypot(m[0], m[2]) < 4.5 for m in a["mob"])
        t, h = -100, -100                                   # -100 = tidak dinilai
        ev = next((d for d in dekat if d["t"] == "hancur"), None) \
            or next((d for d in dekat if d["t"] == "pasang" and d["w"] <= b["w"]), None)
        maju, kanan = dx * fx + dz * fz, dx * rx + dz * rz
        arah = 0 if math.hypot(dx, dz) <= 0.1 else \
            (1 if maju > 0 else 2) if abs(maju) >= abs(kanan) else (4 if kanan > 0 else 3)
        if b["ayun"] and musuh and not ev:
            x = 7
        elif ev:
            x = 5 if ev["t"] == "hancur" else 6
            t = min(3, max(0, ev["di"][1] - math.floor(a["p"][1] + 0.2) + 1))
            if x == 6:
                h = TIRU_BAHAN.index(ev["blok"]) if ev["blok"] in TIRU_BAHAN else len(TIRU_BAHAN)
        else:
            x = arah                                        # 0 diam, 1-4 jalan (pelan pun dihitung)
            lama_b = b["w"] - a["w"]
            if kategori_barang(b["pegang"]) != kategori_barang(a["pegang"]):
                x = TIRU_AKSI.index("ganti")
            elif arah == 1 and 0 < lama_b <= 1.5:           # ragam gerak maju
                laju = math.hypot(dx, dz) / lama_b
                sebelum = math.dist((saat[i - 1]["p"][0], saat[i - 1]["p"][2]), (a["p"][0], a["p"][2])) \
                    / max(a["w"] - saat[i - 1]["w"], .1) if i else 9
                if b["p"][1] - a["p"][1] >= .8:
                    x = TIRU_AKSI.index("lompat")
                elif laju > 4.8:
                    x = TIRU_AKSI.index("lari")
                elif .3 < laju < 1.6 and .3 < sebelum < 1.6:
                    x = TIRU_AKSI.index("pelan")
        aksi.append(x); belok.append(0 if putar < -20 else 2 if putar > 20 else 1)
        tinggi.append(t); bahan.append(h); jalan.append(arah)
        barang.append(kategori_barang(b["pegang"]) if x == TIRU_AKSI.index("ganti") else -100)

    # "saya rakit ..." diketik sesudah meracik: tandai 2 detik sebelumnya sebagai tindakan meracik
    for w in racik:
        for i in [i for i, a in enumerate(saat[:len(aksi)]) if a["w"] <= w][-4:]:
            if w - saat[i]["w"] < 5:
                aksi[i] = TIRU_AKSI.index("racik")

    for nama_aksi, waktu in (("pintu", pintu), ("makan", makan)):
        for w in waktu:                         # tandai 1-2 detik menjelang kejadian
            for i, a in enumerate(saat[:len(aksi)]):
                if 0 <= w - a["w"] <= (1.0 if nama_aksi == "pintu" else 2.0):
                    aksi[i] = TIRU_AKSI.index(nama_aksi)

    # 2) fitur + tujuan
    potongan, x, y, k = [], [], [], 0
    aksi_lalu, belok_lalu = 0, 1
    for i in range(len(saat) - 1):
        a = saat[i]
        if saat[i + 1]["w"] - a["w"] > 3:
            potongan.append((x, y)); x, y, aksi_lalu, belok_lalu = [], [], 0, 1
            continue
        while k < len(kejadian) and kejadian[k]["w"] <= a["w"]:
            k += 1
        rumah = a.get("rumah") or rumah_tebakan
        tujuan = a.get("tj") or tebak_tujuan(saat, kejadian, aksi, i, k, rumah)
        luas = zlib.decompress(base64.b64decode(a["luas"])) if "luas" in a else None
        ciri = fitur_tiru(a["blok"], a["pegang"], a["pitch"], a["jam"], a["hujan"],
                          [tuple(m) for m in a["mob"]], a["yaw"], aksi_lalu, belok_lalu)
        x.append(ciri + fitur_tambahan(tujuan, a["p"], a["yaw"], rumah, luas))
        # return: 1 tepat sebelum kayu tertebang, mengecil untuk langkah yang lebih jauh sebelumnya (maksimal 10 detik)
        nilai_r = max([r * GAMMA ** (2 * (w - a["w"])) for w, r in hadiah if 0 <= w - a["w"] <= 10], default=0)
        y.append((aksi[i], belok[i], tinggi[i], bahan[i], jalan[i], barang[i], int(round(1000 * min(nilai_r, 1)))))
        aksi_lalu, belok_lalu = aksi[i], belok[i]
    potongan.append((x, y))
    return [(np.array(x, np.float32), np.array(y)) for x, y in potongan if len(x) >= 40]

os.makedirs(FOLDER_HASIL, exist_ok=True)
berkas = sorted(glob.glob(os.path.join(FOLDER_DATA, "**", "*.jsonl"), recursive=True))
if not berkas:
    raise SystemExit("Tidak ada file .jsonl di " + FOLDER_DATA)

data, sudah = [], set()
for nama in berkas:
    with open(nama, "rb") as f:
        sidik = hashlib.md5(f.read()).hexdigest()
    if sidik in sudah:
        print("lewati (salinan sama):", os.path.basename(nama)); continue
    sudah.add(sidik)
    try:
        potongan = baca(nama)
    except Exception as e:
        print("lewati (gagal dibaca):", os.path.basename(nama), repr(e)); continue
    print("%-45s %6d cuplikan" % (os.path.basename(nama), sum(len(x) for x, _ in potongan)))
    data += potongan

total = sum(len(x) for x, _ in data)
print("TOTAL: %d cuplikan (sekitar %.1f jam main)" % (total, total / 7200))
print("cuplikan menuju reward kayu: %d" % sum(int((y[:, 6] > 0).sum()) for _, y in data))

# ── latih Transformer ──
import copy, time
import torch
from torch import nn
from torch.nn import functional as F

L, D, LAPIS = (128, 160, 4) if UKURAN == "besar" else (128, 64, 2)
KEPALA = {"aksi": len(TIRU_AKSI), "belok": 3, "tinggi": 4, "bahan": len(TIRU_BAHAN) + 1, "jalan": 5, "barang": 9}
alat = "cuda" if torch.cuda.is_available() else "cpu"
torch.manual_seed(0)
rng = np.random.default_rng(1)

# 85% awal tiap potongan untuk latihan, 15% akhir untuk menguji
latih = [(x[:int(len(x) * .85)], y[:int(len(x) * .85)]) for x, y in data]
uji = [(x[int(len(x) * .85):], y[int(len(x) * .85):]) for x, y in data]
bobot = np.array([max(0, len(x) - L + 1) for x, _ in latih], float)
if bobot.sum() == 0:
    raise SystemExit("Data terlalu sedikit. Rekam lebih lama.")
terbanyak = np.bincount(np.concatenate([y[:, 0] for _, y in latih])).argmax()
isi = latih[0][0].shape[1]
T0 = isi - 46 - 4 - len(TUJUAN)


class Transformer(nn.Module):
    def __init__(self):
        super().__init__()
        self.masuk = nn.Linear(isi, D)
        self.posisi = nn.Parameter(torch.randn(L, D) * .02)
        lapis = nn.TransformerEncoderLayer(D, 4, D * 4, dropout=.25, activation="gelu",
                                           batch_first=True, norm_first=True)
        self.badan = nn.TransformerEncoder(lapis, LAPIS, nn.LayerNorm(D), enable_nested_tensor=False)
        self.kepala = nn.ModuleDict({k: nn.Linear(D, n) for k, n in KEPALA.items()})

    def forward(self, x):
        t = x.shape[1]
        sebab = torch.triu(torch.ones(t, t, dtype=torch.bool, device=x.device), 1)
        o = self.badan(self.masuk(x) + self.posisi[:t], mask=sebab)
        return {k: l(o) for k, l in self.kepala.items()}


otak = Transformer().to(alat)
print("alat:", alat, "| parameter:", sum(p.numel() for p in otak.parameters()))
opt = torch.optim.AdamW(otak.parameters(), 3e-4, weight_decay=.1)

# jendela uji: tiap cuplikan hanya melihat L cuplikan terakhir, sama seperti di permainan
jendela = [(x[max(0, i - L + 1):i + 1], int(y[i, 0])) for x, y in uji for i in range(len(x))]


@torch.no_grad()
def nilai(tanpa_tujuan=False):
    otak.eval()
    rugi = benar = 0
    for n in range(1, L + 1):
        grup = [(x, t) for x, t in jendela if len(x) == n]
        for a in range(0, len(grup), 256):
            bagian = grup[a:a + 256]
            isian = np.stack([x for x, _ in bagian])
            if tanpa_tujuan:
                isian[:, :, T0:T0 + len(TUJUAN)] = 0
            k = otak(torch.from_numpy(isian).to(alat))["aksi"][:, -1]
            t = torch.tensor([t for _, t in bagian], device=alat)
            rugi += F.cross_entropy(k, t, reduction="sum").item()
            benar += (k.argmax(1) == t).sum().item()
    otak.train()
    return rugi / len(jendela), 100 * benar / len(jendela)


# masukan yang tidak pernah berisi data (mis. pandangan luas di rekaman lama) dimatikan, supaya tidak jadi gangguan
mati = torch.from_numpy(~np.any(np.concatenate([x for x, _ in latih]) != 0, axis=0))
if not PANDANGAN_LUAS or np.mean(np.concatenate([x[:, 641] for x, _ in latih])) < .5:
    mati[641:] = True      # datanya masih terlalu sedikit
print("masukan yang belum punya data:", int(mati.sum()))
def satu_langkah(otak, opt, latih, bobot):
    xs, ys = [], []
    for i in rng.choice(len(latih), 16, p=bobot / bobot.sum()):
        x, y = latih[i]
        a = rng.integers(len(x) - L + 1)
        x = x[a:a + L].copy()
        x[rng.random(L) < .3, T0 - 11:T0] = 0      # kadang sembunyikan "tindakan tadi" supaya tidak asal menyalin
        if rng.random() < .3:
            x[:, T0:T0 + len(TUJUAN)] = 0
        xs.append(x); ys.append(y[a:a + L])
    keluar = otak(torch.from_numpy(np.stack(xs)).to(alat))
    y = torch.from_numpy(np.stack(ys)).to(alat)
    total_rugi = 0
    w = 1 + BOBOT_REWARD * y[..., 6].reshape(-1).float() / 1000      # langkah menuju reward dihitung lebih berat
    for j, (k, m) in enumerate(KEPALA.items()):
        t = y[..., j].reshape(-1)
        if (t >= 0).any():
            salah = F.cross_entropy(keluar[k].reshape(-1, m), t, ignore_index=-100, reduction="none")
            total_rugi = total_rugi + (salah * w).sum() / w[t >= 0].sum() * (1 if j == 0 else .4)
    opt.zero_grad(); total_rugi.backward()
    nn.utils.clip_grad_norm_(otak.parameters(), 1)
    opt.step()


tujuan = os.path.join(FOLDER_HASIL, "otak_tiru_transformer.pth")
terbaik, simpan, sabar, hasil, mulai, terbaik_di = 1e9, None, 0, 0, time.time(), 100
for putaran in range(1, 20001):
    satu_langkah(otak, opt, latih, bobot)
    if putaran % 100 == 0:
        r, benar = nilai()
        print("putaran %5d  tebakan benar %.1f%%  rugi %.3f  %.0f dtk" % (putaran, benar, r, time.time() - mulai))
        if r < terbaik:
            terbaik, sabar, hasil, terbaik_di = r, 0, benar, putaran
            simpan = {k: v.detach().cpu().clone() for k, v in otak.state_dict().items()}
            simpan["masuk.weight"][:, mati] = 0
            torch.save(simpan, tujuan)          # langsung ke Drive, aman kalau Colab terputus
        else:
            sabar += 1
            if sabar >= 8:
                break

otak.load_state_dict(simpan)
buta = nilai(tanpa_tujuan=True)[1]
ulang = 100 * np.mean([x[-1, T0 - 11:T0 - 3].argmax() == t for x, t in jendela])
banyak = 100 * np.mean([t == terbanyak for _, t in jendela])
print("\nDi bagian rekaman yang tidak dipakai latihan:")
print("  tujuan diberikan     : %.1f%%  (agak curang: tujuan rekaman lama disimpulkan dari masa depan)" % hasil)
print("  tanpa tujuan         : %.1f%%  (angka yang jujur untuk dibandingkan)" % buta)
print("  asal ulangi yang tadi: %.1f%%" % ulang)
print("  asal tebak terbanyak : %.1f%%" % banyak)
# ujian selesai: latih otak baru dari awal dengan 100% data, sebanyak putaran terbaik tadi
semua = data
bobot_semua = np.array([max(0, len(x) - L + 1) for x, _ in semua], float)
mati = torch.from_numpy(~np.any(np.concatenate([x for x, _ in semua]) != 0, axis=0))
if not PANDANGAN_LUAS or np.mean(np.concatenate([x[:, 641] for x, _ in semua])) < .5:
    mati[641:] = True      # datanya masih terlalu sedikit
torch.manual_seed(0)
otak = Transformer().to(alat)
opt = torch.optim.AdamW(otak.parameters(), 3e-4, weight_decay=.1)
print("\nMelatih ulang dengan SEMUA data (%d cuplikan, %d putaran)..." % (sum(len(x) for x, _ in semua), terbaik_di))
for putaran in range(1, terbaik_di + 1):
    satu_langkah(otak, opt, semua, bobot_semua)
simpan = {k: v.detach().cpu().clone() for k, v in otak.state_dict().items()}
simpan["masuk.weight"][:, mati] = 0
torch.save(simpan, tujuan)
print("Tersimpan: %s (%.1f MB)" % (tujuan, os.path.getsize(tujuan) / 1e6))
