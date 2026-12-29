// @permissions launch
const ctx = canvas.getContext("2d");
const dark = matchMedia("(prefers-color-scheme: dark)");
const reduced = matchMedia("(prefers-reduced-motion: reduce)");
const russian = navigator.language.startsWith("ru");

const colors = {
    light: ["#f1edf9", "#211c2c", "#ddd2fa", "#291650", "#65558f"],
    dark: ["#282332", "#eee7fa", "#4b3b70", "#efe4ff", "#d0bcff"],
};
const messages = russian
    ? { idle: "Переключить", pending: "Переключаем…", sent: "Команда отправлена", unavailable: "Нужен Happ", update: "Обновите лаунчер" }
    : { idle: "Tap to toggle", pending: "Switching…", sent: "Command sent", unavailable: "Happ unavailable", update: "Update launcher" };

let state = "idle";
let pressedAt = -Infinity;
let resetTimer = 0;
let frame = 0;

function rounded(x, y, width, height, radius, fill) {
    ctx.fillStyle = fill;
    ctx.beginPath();
    ctx.roundRect(x, y, width, height, radius);
    ctx.fill();
}

function draw(now = performance.now()) {
    frame = 0;
    const [surface, onSurface, container, onContainer, accent] = colors[dark.matches ? "dark" : "light"];
    const progress = reduced.matches ? 1 : Math.min(1, (now - pressedAt) / 440);
    const pulse = Math.sin(Math.PI * progress);

    ctx.clearRect(0, 0, 240, 240);
    ctx.save();
    ctx.translate(120, 120);
    ctx.scale(1 - pulse * 0.045, 1 - pulse * 0.045);
    ctx.translate(-120, -120);
    rounded(15, 18, 210, 204, 42, surface);
    rounded(70, 38, 100, 100, 34 - pulse * 15, container);

    if (progress < 1) {
        ctx.save();
        ctx.globalAlpha = 0.42 * (1 - progress);
        ctx.strokeStyle = accent;
        ctx.lineWidth = 3;
        ctx.beginPath();
        ctx.arc(120, 88, 34 + 22 * progress, 0, 2 * Math.PI);
        ctx.stroke();
        ctx.restore();
    }

    ctx.save();
    ctx.translate(120, 88);
    ctx.rotate(pulse * 0.23);
    ctx.strokeStyle = onContainer;
    ctx.lineWidth = 5;
    ctx.lineCap = "round";
    ctx.beginPath();
    ctx.moveTo(0, -23);
    ctx.lineTo(0, -3);
    ctx.stroke();
    ctx.beginPath();
    ctx.arc(0, 2, 19, -Math.PI / 4, 5 * Math.PI / 4);
    ctx.stroke();
    ctx.restore();

    ctx.textAlign = "center";
    ctx.fillStyle = onSurface;
    ctx.font = "600 25px sans-serif";
    ctx.fillText("Happ VPN", 120, 171);
    ctx.fillStyle = accent;
    ctx.font = "500 15px sans-serif";
    ctx.fillText(messages[state], 120, 198, 180);
    ctx.restore();
    if (progress < 1) frame = requestAnimationFrame(draw);
}

function show(next, duration) {
    clearTimeout(resetTimer);
    state = next;
    if (frame) cancelAnimationFrame(frame);
    draw();
    resetTimer = setTimeout(() => {
        state = "idle";
        if (frame) cancelAnimationFrame(frame);
        draw();
    }, duration);
}

canvas.addEventListener("launchertap", ({ detail }) => {
    if (state === "pending" || performance.now() - pressedAt < 750) return;
    if (detail.x < 15 || detail.x > 225 || detail.y < 18 || detail.y > 222) return;
    pressedAt = performance.now();
    if (typeof detail.requestHappToggle !== "function") {
        show("update", 2500);
        return;
    }
    detail.requestHappToggle();
    show("pending", 2500);
});

canvas.addEventListener("launcherhappresult", ({ detail }) => {
    show(detail.status === "sent" ? "sent" : "unavailable", 2100);
});
dark.addEventListener("change", () => {
    if (frame) cancelAnimationFrame(frame);
    draw();
});
draw();
