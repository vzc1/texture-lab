const demo = document.getElementById('demo'), pause = document.getElementById('pause');
const label = () => { pause.textContent = demo.paused ? 'Play' : 'Pause'; };
pause.addEventListener('click', () => { if (demo.paused) demo.play().catch(() => {}); else demo.pause(); });
demo.addEventListener('play', label);
demo.addEventListener('pause', label);
if (matchMedia('(prefers-reduced-motion: reduce)').matches) { demo.autoplay = false; demo.pause(); }
label();
