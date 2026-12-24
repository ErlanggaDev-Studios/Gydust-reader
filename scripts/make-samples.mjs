// Membuat file contoh untuk menguji impor semua format.
import { mkdir, writeFile } from 'node:fs/promises';
import JSZip from 'jszip';

const outDir = new URL('../samples/', import.meta.url);
await mkdir(outDir, { recursive: true });

const para = (text) => `<p>${text}</p>`;
const filler = Array.from({ length: 10 }, (_, i) =>
  para(`Paragraf ${i + 1}. Pagi itu udara masih dingin ketika ia membuka jendela dan mendengar suara kota perlahan bangun. Cahaya matahari menembus tirai tipis dan jatuh di atas meja kayu yang penuh buku.`),
).join('\n');

// ---------- EPUB ----------
{
  const zip = new JSZip();
  zip.file('mimetype', 'application/epub+zip', { compression: 'STORE' });
  zip.file(
    'META-INF/container.xml',
    `<?xml version="1.0"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
  <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>
</container>`,
  );
  zip.file(
    'OEBPS/content.opf',
    `<?xml version="1.0" encoding="utf-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="uid">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:identifier id="uid">urn:uuid:gydust-sample-epub</dc:identifier>
    <dc:title>Jejak Pagi</dc:title>
    <dc:creator>Putra</dc:creator>
    <dc:language>id</dc:language>
    <meta property="dcterms:modified">2026-01-01T00:00:00Z</meta>
  </metadata>
  <manifest>
    <item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>
    <item id="c1" href="chapter1.xhtml" media-type="application/xhtml+xml"/>
    <item id="c2" href="chapter2.xhtml" media-type="application/xhtml+xml"/>
  </manifest>
  <spine><itemref idref="c1"/><itemref idref="c2"/></spine>
</package>`,
  );
  zip.file(
    'OEBPS/nav.xhtml',
    `<?xml version="1.0" encoding="utf-8"?>
<!DOCTYPE html>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">
<head><title>Daftar Isi</title></head>
<body>
  <nav epub:type="toc"><h1>Daftar Isi</h1>
    <ol>
      <li><a href="chapter1.xhtml">Bab 1: Jendela Pagi</a></li>
      <li><a href="chapter2.xhtml">Bab 2: Jalan Pulang</a></li>
    </ol>
  </nav>
</body>
</html>`,
  );
  const chapter = (title, body) => `<?xml version="1.0" encoding="utf-8"?>
<!DOCTYPE html>
<html xmlns="http://www.w3.org/1999/xhtml">
<head><title>${title}</title></head>
<body><h1>${title}</h1>${body}</body>
</html>`;
  zip.file('OEBPS/chapter1.xhtml', chapter('Bab 1: Jendela Pagi', para('Ia membuka jendela dan dunia menyapa.') + filler));
  zip.file('OEBPS/chapter2.xhtml', chapter('Bab 2: Jalan Pulang', para('Sore memberitahu bahwa perjalanan selalu punya arah pulang.') + filler));
  await writeFile(new URL('contoh-jejak-pagi.epub', outDir), await zip.generateAsync({ type: 'nodebuffer', mimeType: 'application/epub+zip' }));
}

// ---------- DOCX ----------
{
  const zip = new JSZip();
  zip.file(
    '[Content_Types].xml',
    `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>`,
  );
  zip.file(
    '_rels/.rels',
    `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>`,
  );
  const p = (text, style) => `<w:p>${style ? `<w:pPr><w:pStyle w:val="${style}"/></w:pPr>` : ''}<w:r><w:t xml:space="preserve">${text}</w:t></w:r></w:p>`;
  // Sampul dan bab memakai format langsung (tebal + ukuran), sama seperti ekspor DOCX Gydust.
  const direct = (text, size, { bold = false, color } = {}) =>
    `<w:p><w:pPr><w:spacing w:after="120" w:line="300" w:lineRule="auto"/></w:pPr><w:r><w:rPr>${bold ? '<w:b/>' : ''}<w:sz w:val="${size}"/>${color ? `<w:color w:val="${color}"/>` : ''}</w:rPr><w:t xml:space="preserve">${text}</w:t></w:r></w:p>`;
  const body = [
    direct('Surat Lama', 56, { bold: true }),
    direct('Putra', 24, { color: '444444' }),
    direct('Bab Satu: Surat Lama', 40, { bold: true }),
    p('Surat itu ditemukan di laci meja, terlipat rapi dengan tinta yang sudah memudar.'),
    p('Ia membacanya pelan-pelan, kata demi kata, seolah setiap kalimat membuka pintu yang lama terkunci.'),
    direct('Bab Dua: Balasan', 40, { bold: true }),
    p('Malamnya ia menulis balasan. Tidak panjang, hanya beberapa baris, tetapi cukup untuk memulai lagi.'),
    p('Ia mengisi amplop, menempel perangko, lalu menitipkannya di kotak pos ujung gang.'),
    direct('Bab Tiga: Kabar', 40, { bold: true }),
    p('Beberapa minggu kemudian, sebuah kartu pos datang dari kota yang jauh.'),
    p('Tulisan tangannya masih sama, dan kalimat terakhirnya hanya berbunyi: sampai jumpa lagi.'),
  ].join('');
  zip.file(
    'word/document.xml',
    `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>${body}<w:sectPr/></w:body>
</w:document>`,
  );
  await writeFile(new URL('contoh-surat-lama.docx', outDir), await zip.generateAsync({ type: 'nodebuffer' }));
}

// ---------- PDF (2 halaman, teks sederhana) ----------
{
  const pageText = (lines) =>
    lines.map(([text, size], i) => `BT /F1 ${size} Tf 72 ${720 - i * 34} Td (${text}) Tj ET`).join('\n');
  const page1 = pageText([
    ['Buku Contoh PDF', 24],
    ['Bab 1: Halaman Pertama', 16],
    ['Ini adalah teks contoh di halaman pertama.', 12],
    ['Dokumen ini dibuat untuk menguji pembaca PDF.', 12],
  ]);
  const page2 = pageText([
    ['Bab 2: Halaman Kedua', 16],
    ['Halaman kedua berisi lanjutan bacaan.', 12],
    ['Gulir ke bawah untuk melihat halaman ini.', 12],
  ]);
  const objects = [
    '<< /Type /Catalog /Pages 2 0 R >>',
    '<< /Type /Pages /Kids [3 0 R 4 0 R] /Count 2 >>',
    '<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 5 0 R /Resources << /Font << /F1 7 0 R >> >> >>',
    '<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 6 0 R /Resources << /Font << /F1 7 0 R >> >> >>',
    `<< /Length ${page1.length} >>\nstream\n${page1}\nendstream`,
    `<< /Length ${page2.length} >>\nstream\n${page2}\nendstream`,
    '<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>',
    '<< /Title (Catatan Perjalanan) /Author (Putra) >>',
  ];
  let pdf = '%PDF-1.4\n';
  const offsets = [0];
  objects.forEach((obj, i) => {
    offsets.push(pdf.length);
    pdf += `${i + 1} 0 obj\n${obj}\nendobj\n`;
  });
  const xrefAt = pdf.length;
  pdf += `xref\n0 ${objects.length + 1}\n0000000000 65535 f \n`;
  for (let i = 1; i <= objects.length; i++) pdf += `${String(offsets[i]).padStart(10, '0')} 00000 n \n`;
  pdf += `trailer\n<< /Size ${objects.length + 1} /Root 1 0 R /Info 8 0 R >>\nstartxref\n${xrefAt}\n%%EOF\n`;
  await writeFile(new URL('contoh-catatan-perjalanan.pdf', outDir), pdf, 'latin1');
}

// ---------- Markdown ----------
await writeFile(
  new URL('contoh-catatan-markdown.md', outDir),
  `# Bab 1: Kopi di Pagi Hari

Aroma kopi memenuhi dapur kecil. Ia menuangkan air panas perlahan-lahan.

> Catatan kecil: nikmati pagi sebelum sibuk.

## Daftar tugas hari ini

- Menulis satu halaman
- Membaca dua bab
- Berjalan kaki sore

# Bab 2: Sore yang Tenang

Sore datang dengan warna jingga. Ia duduk di teras dan membuka buku catatan lamanya.

1. Menutup buku
2. Menyalakan lampu
3. Bersiap tidur
`,
  'utf8',
);

// ---------- HTML ----------
await writeFile(
  new URL('contoh-catatan-html.html', outDir),
  `<!doctype html>
<html lang="id">
<head><meta charset="utf-8"><title>Catatan HTML</title><style>body{color:red}</style></head>
<body>
  <h1>Bab 1: Hujan Pertama</h1>
  <p>Hujan turun sejak subuh. Awan gelap menyelimuti atap rumah.</p>
  <script>document.body.innerHTML = '<h1>DISERANG</h1>';</script>
  <p>Ia menutup jendela dan menyalakan lampu meja.</p>
  <h1>Bab 2: Setelah Hujan</h1>
  <p>Udara terasa segar. Jalanan basah memantulkan cahaya lampu.</p>
  <p><strong>Selesai.</strong> Terima kasih sudah membaca.</p>
</body>
</html>`,
  'utf8',
);

// ---------- TXT ----------
await writeFile(
  new URL('contoh-teks-polos.txt', outDir),
  `Surat untuk Pembaca

Ini file teks biasa tanpa judul bab. Semua paragraf ditampilkan apa adanya.

Baris baru di dalam paragraf
tetap dipertahankan sebagai baris baru.

Paragraf terakhir cukup pendek.`,
  'utf8',
);

// ---------- File rusak / tidak didukung untuk uji pesan galat ----------
await writeFile(new URL('rusak.epub', outDir), 'ini bukan file epub', 'utf8');
await writeFile(new URL('rusak.pdf', outDir), 'ini bukan file pdf', 'utf8');
await writeFile(new URL('format-aneh.xyz', outDir), 'format tidak dikenal', 'utf8');

console.log('Sample files written to', outDir.pathname);
