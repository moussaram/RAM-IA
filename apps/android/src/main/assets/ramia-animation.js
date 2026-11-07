
        window.onload = function() {
            const orbCanvas = document.getElementById('jarvisOrbCanvas');
            const orbCtx = orbCanvas.getContext('2d');

            function resizeOrbCanvas() {
                const rect = orbCanvas.parentElement.getBoundingClientRect();
                orbCanvas.width = rect.width * window.devicePixelRatio || rect.width;
                orbCanvas.height = rect.height * window.devicePixelRatio || rect.height;
            }
            resizeOrbCanvas();
            window.addEventListener('resize', resizeOrbCanvas);

            // Animation variables
            let angle = 0;
            let audioIntensity = 1.0; // Dynamic multiplier controlled by listening state
            let isListening = false;

            // Particles
            const particlesCount = 70;
            const particles = [];
            for (let i = 0; i < particlesCount; i++) {
                particles.push({
                    x: (Math.random() - 0.5) * 200,
                    y: (Math.random() - 0.5) * 200,
                    size: Math.random() * 2 + 0.5,
                    speedX: (Math.random() - 0.5) * 0.8,
                    speedY: (Math.random() - 0.5) * 0.8,
                    color: ['#38bdf8', '#c084fc', '#f59e0b', '#06b6d4'][Math.floor(Math.random() * 4)]
                });
            }

            function drawJarvisOrb() {
                const width = orbCanvas.width;
                const height = orbCanvas.height;
                const centerX = width / 2;
                const centerY = height / 2;
                const baseRadius = Math.min(width, height) * 0.28;

                orbCtx.clearRect(0, 0, width, height);

                const coreGlow = orbCtx.createRadialGradient(centerX, centerY, 0, centerX, centerY, baseRadius * 1.5);
                coreGlow.addColorStop(0, 'rgba(56, 189, 248, 0.35)');
                coreGlow.addColorStop(0.5, 'rgba(168, 85, 247, 0.2)');
                coreGlow.addColorStop(1, 'rgba(3, 7, 18, 0)');

                orbCtx.fillStyle = coreGlow;
                orbCtx.beginPath();
                orbCtx.arc(centerX, centerY, baseRadius * 1.6, 0, Math.PI * 2);
                orbCtx.fill();

                const ringCount = 3;
                for (let i = 0; i < ringCount; i++) {
                    orbCtx.save();
                    orbCtx.translate(centerX, centerY);
                    
                    // Rotate each ring differently
                    const currentAngle = angle * (i % 2 === 0 ? 1 : -1) * (0.8 + i * 0.2);
                    orbCtx.rotate(currentAngle + (i * Math.PI / 3));
                    
                    // Scale for 3D tilt effect
                    const tiltX = 1;
                    const tiltY = 0.35 + (i * 0.15);
                    orbCtx.scale(tiltX, tiltY);

                    orbCtx.beginPath();
                    const rx = baseRadius * (1.1 + i * 0.15) * (0.95 + Math.sin(angle * 2) * 0.05 * audioIntensity);
                    const ry = rx;
                    orbCtx.arc(0, 0, rx, 0, Math.PI * 2);

                    // Gradient for rings
                    const strokeGrad = orbCtx.createLinearGradient(-rx, -ry, rx, ry);
                    strokeGrad.addColorStop(0, '#38bdf8');
                    strokeGrad.addColorStop(0.5, '#c084fc');
                    strokeGrad.addColorStop(1, '#f59e0b');

                    orbCtx.strokeStyle = strokeGrad;
                    orbCtx.lineWidth = 2.5 * (window.devicePixelRatio || 1);
                    orbCtx.shadowBlur = 15;
                    orbCtx.shadowColor = i % 2 === 0 ? '#38bdf8' : '#c084fc';
                    orbCtx.stroke();
                    orbCtx.restore();
                }

                particles.forEach(p => {
                    p.x += p.speedX * audioIntensity;
                    p.y += p.speedY * audioIntensity;

                    // Boundary loop
                    if (Math.abs(p.x) > baseRadius * 1.4) p.speedX *= -1;
                    if (Math.abs(p.y) > baseRadius * 1.4) p.speedY *= -1;

                    orbCtx.save();
                    orbCtx.translate(centerX + p.x, centerY + p.y);
                    orbCtx.fillStyle = p.color;
                    orbCtx.shadowBlur = 8;
                    orbCtx.shadowColor = p.color;
                    orbCtx.beginPath();
                    orbCtx.arc(0, 0, p.size * (window.devicePixelRatio || 1), 0, Math.PI * 2);
                    orbCtx.fill();
                    orbCtx.restore();
                });

                const chipSize = baseRadius * 0.7;
                orbCtx.save();
                orbCtx.translate(centerX, centerY);

                // Glow behind chip
                const chipGlow = orbCtx.createRadialGradient(0, 0, 0, 0, 0, chipSize);
                chipGlow.addColorStop(0, 'rgba(168, 85, 247, 0.8)');
                chipGlow.addColorStop(1, 'rgba(56, 189, 248, 0.1)');
                orbCtx.fillStyle = chipGlow;
                orbCtx.beginPath();
                orbCtx.arc(0, 0, chipSize, 0, Math.PI * 2);
                orbCtx.fill();

                // Rounded Square Microchip Boundary
                const squareRadius = chipSize * 0.75;
                orbCtx.strokeStyle = '#38bdf8';
                orbCtx.lineWidth = 3 * (window.devicePixelRatio || 1);
                orbCtx.shadowBlur = 15;
                orbCtx.shadowColor = '#38bdf8';

                orbCtx.beginPath();
                orbCtx.roundRect(-squareRadius / 2, -squareRadius / 2, squareRadius, squareRadius, 12);
                orbCtx.stroke();

                // Chip Circuit Pins
                const pinCount = 3;
                const pinLength = 12 * (window.devicePixelRatio || 1);
                orbCtx.strokeStyle = '#c084fc';
                orbCtx.lineWidth = 2;

                for (let side = 0; side < 4; side++) {
                    orbCtx.rotate(Math.PI / 2);
                    for (let p = -1; p <= 1; p++) {
                        const offset = p * (squareRadius / 3.5);
                        orbCtx.beginPath();
                        orbCtx.moveTo(offset, -squareRadius / 2);
                        orbCtx.lineTo(offset, -squareRadius / 2 - pinLength);
                        orbCtx.stroke();

                        // Pin Head Dot
                        orbCtx.fillStyle = '#06b6d4';
                        orbCtx.beginPath();
                        orbCtx.arc(offset, -squareRadius / 2 - pinLength, 2.5, 0, Math.PI * 2);
                        orbCtx.fill();
                    }
                }

                // Central Letter "R"
                orbCtx.font = `900 ${chipSize * 0.55}px "RAM Terminal", monospace`;
                orbCtx.fillStyle = '#ffffff';
                orbCtx.textAlign = 'center';
                orbCtx.textBaseline = 'middle';
                orbCtx.shadowBlur = 20;
                orbCtx.shadowColor = '#c084fc';
                orbCtx.fillText('R', 0, 2);

                orbCtx.restore();

                // Increment rotation speed
                angle += 0.015 * audioIntensity;
            }

            const specCanvas = document.getElementById('audioSpectrumCanvas');
            const specCtx = specCanvas.getContext('2d');

            function resizeSpecCanvas() {
                const rect = specCanvas.parentElement.getBoundingClientRect();
                specCanvas.width = rect.width * window.devicePixelRatio || rect.width;
                specCanvas.height = rect.height * window.devicePixelRatio || rect.height;
            }
            resizeSpecCanvas();
            window.addEventListener('resize', resizeSpecCanvas);

            let specPhase = 0;

            function drawAudioSpectrum() {
                const w = specCanvas.width;
                const h = specCanvas.height;
                specCtx.clearRect(0, 0, w, h);

                const points = 80;
                const sliceWidth = w / (points - 1);

                // Wave 1: Cyan / Blue Wave
                specCtx.beginPath();
                specCtx.moveTo(0, h);

                for (let i = 0; i < points; i++) {
                    const x = i * sliceWidth;
                    // Normalized distance from center (peak in middle)
                    const normalizedX = (i / points) * 2 - 1; // -1 to 1
                    const centerFactor = Math.exp(-Math.pow(normalizedX * 2.2, 2)); // Gaussian curve peak

                    const sineVal = Math.sin(i * 0.15 + specPhase) * 0.5 + 
                                    Math.sin(i * 0.3 - specPhase * 1.5) * 0.3 + 
                                    Math.cos(i * 0.08 + specPhase) * 0.4;

                    const amplitude = (h * 0.6) * centerFactor * audioIntensity;
                    const y = h - (Math.abs(sineVal) * amplitude + 8);

                    if (i === 0) specCtx.moveTo(x, y);
                    else specCtx.lineTo(x, y);
                }

                const gradBlue = specCtx.createLinearGradient(0, 0, w, 0);
                gradBlue.addColorStop(0, 'rgba(6, 182, 212, 0.8)');
                gradBlue.addColorStop(0.5, 'rgba(56, 189, 248, 0.95)');
                gradBlue.addColorStop(1, 'rgba(168, 85, 247, 0.8)');

                specCtx.strokeStyle = gradBlue;
                specCtx.lineWidth = 3 * (window.devicePixelRatio || 1);
                specCtx.shadowBlur = 12;
                specCtx.shadowColor = '#38bdf8';
                specCtx.stroke();

                // Wave 2: Gold / Orange Secondary Layer
                specCtx.beginPath();
                for (let i = 0; i < points; i++) {
                    const x = i * sliceWidth;
                    const normalizedX = (i / points) * 2 - 1;
                    const centerFactor = Math.exp(-Math.pow(normalizedX * 1.8, 2));

                    const sineVal = Math.cos(i * 0.2 - specPhase * 1.2) * 0.6 + 
                                    Math.sin(i * 0.1 + specPhase) * 0.4;

                    const amplitude = (h * 0.45) * centerFactor * audioIntensity;
                    const y = h - (Math.abs(sineVal) * amplitude + 4);

                    if (i === 0) specCtx.moveTo(x, y);
                    else specCtx.lineTo(x, y);
                }

                const gradGold = specCtx.createLinearGradient(0, 0, w, 0);
                gradGold.addColorStop(0, 'rgba(168, 85, 247, 0.6)');
                gradGold.addColorStop(0.5, 'rgba(245, 158, 11, 0.9)');
                gradGold.addColorStop(1, 'rgba(236, 72, 153, 0.6)');

                specCtx.strokeStyle = gradGold;
                specCtx.lineWidth = 2 * (window.devicePixelRatio || 1);
                specCtx.shadowBlur = 10;
                specCtx.shadowColor = '#f59e0b';
                specCtx.stroke();

                specPhase += 0.08 * audioIntensity;
            }

            function animate() {
                drawJarvisOrb();
                drawAudioSpectrum();
                requestAnimationFrame(animate);
            }
            animate();

            const micBtn = document.getElementById('micButton');
            const userInput = document.getElementById('userInput');

            micBtn.addEventListener('click', function() {
                if (window.RamiaNative) window.RamiaNative.onMicClick();
            });
            const sendButton = document.getElementById('sendButton');
            function sendText() {
                const value = userInput.value.trim();
                if (!value) return;
                if (window.RamiaNative) window.RamiaNative.onTextSubmit(value);
                userInput.value = '';
            }
            sendButton.addEventListener('click', sendText);
            userInput.addEventListener('keydown', function(event) {
                if (event.key === 'Enter') { event.preventDefault(); sendText(); }
            });
            document.getElementById('menuButton').addEventListener('click', function() {
                if (window.RamiaNative) window.RamiaNative.onOpenMenu();
            });
            let responseTarget = '';
            let responseTimer = null;
            function paintResponse(text) {
                const response = document.getElementById('response');
                response.replaceChildren();
                // Emphasize short, recognisable cues while keeping the answer as ordinary prose.
                const cue = /\*\*[^*]+\*\*|(à retenir|important|en résumé|étape \d+|attention|avertissement|erreur|critique)/gi;
                let cursor = 0;
                for (const match of text.matchAll(cue)) {
                    response.append(document.createTextNode(text.slice(cursor, match.index)));
                    const span = document.createElement('span');
                    span.className = /attention|avertissement|erreur|critique/i.test(match[0]) ? 'warning' : 'key';
                    span.textContent = match[0].replace(/^\*\*|\*\*$/g, '');
                    response.append(span);
                    cursor = match.index + match[0].length;
                }
                response.append(document.createTextNode(text.slice(cursor)));
            }
            function generateResponse(text) {
                if (text === responseTarget) return;
                responseTarget = text;
                if (responseTimer) clearInterval(responseTimer);
                const response = document.getElementById('response');
                response.dataset.typing = 'true';
                response.hidden = !text;
                const characters = Array.from(text);
                let index = 0;
                paintResponse('');
                responseTimer = setInterval(() => {
                    // Add a small batch per frame interval for a smooth, readable terminal stream.
                    index = Math.min(characters.length, index + (characters.length > 900 ? 4 : 2));
                    paintResponse(characters.slice(0, index).join(''));
                    response.scrollTop = response.scrollHeight;
                    if (index >= characters.length) {
                        clearInterval(responseTimer);
                        responseTimer = null;
                        response.dataset.typing = 'false';
                    }
                }, 24);
            }
            window.ramiaUpdate = function(state, notice, reply, quota) {
                const status = document.getElementById('statusLabel');
                const statusText = {IDLE:'PRÊT À VOUS ÉCOUTER', LISTENING:'RAM ÉCOUTE', THINKING:'RAM RÉFLÉCHIT', SPEAKING:'RAM PARLE', ERROR:'UNE ERREUR EST SURVENUE'};
                status.textContent = statusText[state] || statusText.IDLE;
                document.getElementById('notice').textContent = notice || '';
                const response = document.getElementById('response');
                generateResponse(reply || '');
                document.getElementById('quota').textContent = quota || '';
                isListening = state === 'LISTENING';
                micBtn.classList.toggle('listening', isListening);
                micBtn.classList.toggle('speaking', state === 'SPEAKING');
                audioIntensity = state === 'LISTENING' ? 2.2 : state === 'SPEAKING' ? 1.7 : state === 'THINKING' ? 1.35 : 1.0;
            };
        };
    
