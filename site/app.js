(function(){
  // Po podaniu adresu Modrinth: dodac location.href = URL w obsludze klikniecia
  var cb = document.getElementById("cb");
  try { if (!localStorage.getItem("ghost_notice")) cb.classList.add("show"); } catch(e) {}
  document.getElementById("cbo").onclick = function(){ try { localStorage.setItem("ghost_notice","1"); } catch(e) {} cb.classList.remove("show"); };
  var dl = document.getElementById("dl");
  if (!dl) return;
  dl.onclick = function(){
    dl.textContent = "Soon"; dl.classList.add("soon");
  };
})();
