// Uses KaTeX 0.19.0 (https://github.com/KaTeX/KaTeX), bundled under LICENSE.
if (typeof renderMathInElement === "function") {
    renderMathInElement(document.querySelector("main"), {
        delimiters: [{left: "$$", right: "$$", display: true}],
        trust: false,
        maxExpand: 200,
        maxSize: 30
    });
}
