<script>
(function() {
    var theme = localStorage.getItem('theme') || 'light';
    var font  = localStorage.getItem('font') || 'm';
    document.documentElement.className = 'theme-' + theme + ' font-' + font;
})();
</script>
