const strips = [...document.querySelectorAll('.strip')].map(el => ({
  el, part: el.dataset.part, packs: el.dataset.packs.split('|'), at: +el.dataset.at, label: el.querySelector('.tag span')
}));

function show(s, i) {
  s.at = i;
  const img = new Image(520, 906);
  img.alt = '';
  img.src = `img/${s.part}-${i}.webp`;
  img.decode().catch(() => {}).then(() => {
    if (s.at !== i) return; // tapped again before it loaded
    img.className = 'new';
    s.el.insertBefore(img, s.el.querySelector('.tag'));
    s.label.textContent = s.packs[i];
    setTimeout(() => s.el.querySelectorAll('img').forEach(o => { if (o !== img && s.at === i) o.remove(); }), 450);
  });
}

for (const s of strips) {
  s.el.addEventListener('click', () => show(s, (s.at + 1) % s.packs.length));
  const next = () => { new Image().src = `img/${s.part}-${(s.at + 1) % s.packs.length}.webp`; };
  s.el.addEventListener('pointerenter', next);
}

document.getElementById('random').addEventListener('click', () => {
  strips.forEach((s, n) => setTimeout(() => {
    let i = Math.floor(Math.random() * (s.packs.length - 1));
    if (i >= s.at) i++;
    show(s, i);
  }, n * 90));
});
