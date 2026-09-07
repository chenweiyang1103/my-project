<script>
(function() {
    var theme = localStorage.getItem('theme') || 'light';
    var font  = localStorage.getItem('font') || 'm';
    document.documentElement.className = 'theme-' + theme + ' font-' + font;
})();

// 复制文本到剪贴板，成功后按钮短暂显示「已复制」
function copyToClipboard(text, btn) {
    function done(ok) {
        if (!btn) return;
        var old = btn.textContent;
        btn.textContent = ok ? '✓ 已复制' : '✗ 失败';
        setTimeout(function() { btn.textContent = old; }, 1200);
    }
    if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(text).then(function() { done(true); }, function() { done(false); });
    } else {
        try {
            var ta = document.createElement('textarea');
            ta.value = text;
            ta.style.position = 'fixed';
            ta.style.opacity = '0';
            document.body.appendChild(ta);
            ta.focus();
            ta.select();
            var ok = document.execCommand('copy');
            document.body.removeChild(ta);
            done(ok);
        } catch (e) { done(false); }
    }
}

// 复制题干中【样例输入/输出】块的内容
function copyCodeSample(btn) {
    var box = btn && btn.closest ? btn.closest('.code-sample') : null;
    var body = box ? box.querySelector('.code-sample-body') : null;
    if (!body) return;
    copyToClipboard(body.textContent, btn);
}
</script>
