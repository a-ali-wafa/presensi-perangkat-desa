/* Render daftar status perangkat desa (dipakai halaman Beranda dan Warga). */
(function (global) {
  var KUNCI = { 'lencana-hadir': 'hadir', 'lencana-dinas': 'dinas', 'lencana-izin': 'izin',
    'lencana-sakit': 'sakit', 'lencana-tidak': 'tidak', 'lencana-kosong': 'kosong' };
  var SUMBER = {
    gps: 'GPS', gps_lokal: 'GPS', wifi: 'Wi-Fi balai', wifi_lokal: 'Wi-Fi balai',
    ble: 'Beacon BLE', ble_lokal: 'Beacon BLE', manual: 'Input manual', manual_hp: 'Input manual',
    gps_mock_terdeteksi: 'GPS palsu ditolak', demo: 'Contoh demo', seed: 'Contoh demo'
  };

  function inisial(nama) {
    var bagian = String(nama || '').replace(/\./g, ' ').split(/\s+/).filter(Boolean);
    if (!bagian.length) return '?';
    var huruf = bagian[0].charAt(0);
    if (bagian.length > 1) huruf += bagian[1].charAt(0);
    return huruf.toUpperCase();
  }

  function kunci(s) { return s ? (KUNCI[s.css_class] || 'kosong') : 'kosong'; }
  function sumber(s) { return SUMBER[s] || s || 'tidak diketahui'; }

  function el(tag, kelas, teks) {
    var n = document.createElement(tag);
    if (kelas) n.className = kelas;
    if (teks !== undefined) n.textContent = teks;
    return n;
  }

  function kartu(p, s) {
    var k = kunci(s);
    var box = el('article', 'acard st-' + k);
    box.setAttribute('data-status', k);
    var baris = el('div', 'staff-row');

    var av = el('div', 'avatar ' + (s ? 'av-' + k : 'av-kosong'), inisial(p.nama));
    baris.appendChild(av);

    var tengah = el('div', 'staff-mid');
    tengah.appendChild(el('div', 'staff-nm', p.nama));
    var meta = el('div', 'meta-line');
    if (p.jabatan) meta.appendChild(el('span', 'staff-jb', p.jabatan));
    if (s) {
      meta.appendChild(el('span', '', sumber(s.sumber)));
      meta.appendChild(el('span', '', (s.sejak_teks || '-') + ' pukul ' + (s.jam_kejadian || '-')));
      if (s.jam_berlaku && !s.expired) {
        meta.appendChild(el('span', '', 'berlaku s.d. ' + s.jam_berlaku));
      }
    }
    tengah.appendChild(meta);
    baris.appendChild(tengah);

    var kanan = el('div', 'staff-right');
    var lencana = el('span', 'lencana ' + (s ? s.css_class : 'lencana-kosong'), s ? s.label : 'Belum ada data');
    kanan.appendChild(lencana);
    baris.appendChild(kanan);

    box.appendChild(baris);
    if (s && s.expired) box.appendChild(el('p', 'tiny', 'Masa berlaku status sudah lewat, dianggap tidak ada.'));
    return box;
  }

  function renderList(target, data, filter) {
    if (!target) return;
    target.textContent = '';
    var daftar = data.petugas || [];
    var status = data.status || {};
    if (!daftar.length) {
      target.appendChild(el('p', 'empty', 'Belum ada perangkat desa terdaftar.'));
      return;
    }
    var tampil = 0;
    daftar.forEach(function (p) {
      var s = status[p.nama];
      var k = kunci(s);
      if (filter && filter !== 'semua' && filter !== k) return;
      target.appendChild(kartu(p, s));
      tampil += 1;
    });
    if (!tampil) target.appendChild(el('p', 'empty', 'Tidak ada perangkat dengan status tersebut saat ini.'));
  }

  function renderChips(target, r, aktif) {
    if (!target) return;
    var pilih = aktif || 'semua';
    target.textContent = '';
    [['semua', 'Semua', r.total || 0], ['hadir', 'Hadir', r.hadir || 0],
      ['dinas', 'Dinas luar', r.dinas_luar || 0], ['izin', 'Izin', r.izin || 0],
      ['sakit', 'Sakit', r.sakit || 0], ['tidak', 'Tidak ada', r.tidak || 0],
      ['kosong', 'Belum ada data', r.belum || 0]].forEach(function (item) {
      var chip = el('button', 'chip' + (item[0] === pilih ? ' on' : ''), '');
      chip.setAttribute('data-filter', item[0]);
      chip.appendChild(document.createTextNode(item[1]));
      var b = el('b', '', String(item[2]));
      chip.appendChild(b);
      target.appendChild(chip);
    });
  }

  function renderPeople(target, data) {
    if (!target) return;
    target.textContent = '';
    (data.petugas || []).forEach(function (p) {
      var s = (data.status || {})[p.nama];
      target.appendChild(el('span', 'pico ' + (s ? 'av-' + kunci(s) : 'av-kosong'), inisial(p.nama)));
    });
  }

  global.PresensiStatus = {
    renderList: renderList, renderChips: renderChips, renderPeople: renderPeople,
    inisial: inisial, sumber: sumber
  };
})(window);
