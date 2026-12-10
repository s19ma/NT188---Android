"use strict";
const $ = s => document.querySelector(s);
let token = null, selected = null, offset = 0;
let userOffset = 0;
let videoGeneration = 0, userGeneration = 0;
let videoPageLoading = false, userPageLoading = false;
const api = "/api/v1";
function notice(message) { $("#message").textContent = message || ""; }
async function request(path, options = {}) {
  const headers = new Headers(options.headers || {});
  const requestToken = token;
  if (requestToken) headers.set("Authorization", `Bearer ${requestToken}`);
  const response = await fetch(api + path, {...options, headers});
  if (response.status === 401 && requestToken && token === requestToken) { signOut(); throw new Error("Phiên đăng nhập hết hạn. Hãy đăng nhập lại."); }
  const body = response.status === 204 ? null : await response.json().catch(() => null);
  if (!response.ok) { const detail = body?.detail; const error = new Error(typeof detail === "string" ? detail : detail?.message || `Máy chủ báo lỗi ${response.status}`); error.status = response.status; throw error; }
  return body;
}
function signOut() { token = null; selected = null; videoGeneration++; userGeneration++; quizGeneration++; $(".admin-nav").hidden=true; clearTimeout(searchTimer); videoPageLoading=false; userPageLoading=false; quizOffset=0; quizFilters=new URLSearchParams(); $("#quiz-filter").reset(); $("#quiz-stats").replaceChildren(); $("#login-form").reset(); $("#video-form").reset(); ["#users-list","#dictionary-list","#quiz-list","#video-list"].forEach(id=>$(id).replaceChildren()); $("#assets").hidden = true; $("#dashboard").hidden = true; $("#login-panel").hidden = false; $("#logout").hidden = true; updateBackToTop(); }
function jsonOptions(method, body) { return {method, headers: {"Content-Type":"application/json"}, body:JSON.stringify(body)}; }
async function loadOverview() {
  const data = await request("/admin/overview");
  const learning = await request("/admin/learning-overview");
  const labels = [["total_users","Tổng người dùng"],["active_users","Tài khoản đang hoạt động"],["total_videos","Tổng video"],["published_videos","Đã xuất bản"],["draft_videos","Bản nháp"],["archived_videos","Đã lưu trữ"],["quiz_attempts","Lượt làm quiz"]];
  $("#stats").replaceChildren(...labels.map(([key,label]) => { const el=document.createElement("div"); el.className="stat"; const strong=document.createElement("strong"); strong.textContent=data[key]; const span=document.createElement("span"); span.textContent=label; el.append(strong,span); return el; }));
  $("#learning-stats").replaceChildren(...[["dictionary_words","Từ trong từ điển"],["saved_words","Lượt lưu từ của người dùng"],["video_completions","Tiến độ video đã hoàn thành"],["review_count","Tổng lượt ôn từ vựng"]].map(([key,label])=>{const el=document.createElement("div");el.className="stat";const strong=document.createElement("strong");strong.textContent=learning[key];const span=document.createElement("span");span.textContent=label;el.append(strong,span);return el;}));
  const distribution = $("#distribution"); distribution.replaceChildren();
  for (const [key,label] of [["published_videos","Đã xuất bản"],["draft_videos","Bản nháp"],["archived_videos","Đã lưu trữ"]]) { const value=Number(data[key])||0; const total=Number(data.total_videos)||0; const row=document.createElement("div"); row.className="distribution-row"; const text=document.createElement("span"); text.textContent=`${label}: ${value} video`; const bar=document.createElement("progress"); bar.max=total||1; bar.value=value; const ratio=document.createElement("span"); ratio.textContent=total ? Math.round(value*100/total)+"%" : "0%"; row.append(text,bar,ratio); distribution.append(row); }
  await Promise.all([loadTrends(),loadWarnings()]);
}
const videoPageSize = 5;
async function loadVideos(append=false) {
  if (append && videoPageLoading) return;
  const generation = append ? videoGeneration : ++videoGeneration;
  videoPageLoading = true;
  if (!append) { offset=0; $("#video-list").textContent = "Đang tải video…"; $("#more").hidden=true; }
  const more = $("#more");
  more.disabled = true;
  const q=new URLSearchParams({limit:String(videoPageSize + 1),skip:String(offset)}); const search=$("#search").value.trim(); if(search) q.set("q",search); if($("#status-filter").value) q.set("status",$("#status-filter").value);
  if($("#video-level").value) q.set("cefr_level",$("#video-level").value); if($("#video-category").value.trim()) q.set("category",$("#video-category").value.trim());
  let videos;
  try { videos=await request("/admin/videos?"+q); }
  catch (error) { if (generation === videoGeneration && !append) $("#video-list").textContent = "Không tải được video."; throw error; }
  finally {
    if (generation === videoGeneration) {
      videoPageLoading = false;
      more.disabled = false;
    }
  }
  if (generation !== videoGeneration) return;
  const list=$("#video-list");
  if (!append) list.replaceChildren();
  const firstNewIndex = list.children.length;
  const page = videos.slice(0, videoPageSize);
  for(const video of page) { const row=document.createElement("div"); row.className="video"; const details=document.createElement("div"); const title=document.createElement("strong"); title.textContent=video.title; const badge=document.createElement("span"); badge.className="badge"; badge.dataset.status=video.status; badge.textContent=({published:"Đã xuất bản",draft:"Bản nháp",archived:"Đã lưu trữ"})[video.status] || video.status; const info=document.createElement("small"); info.textContent="  "+(video.category || "Chưa có danh mục")+" · "+(video.cefr_level || "Chưa có trình độ"); details.append(title,badge,info); const edit=document.createElement("button"); edit.className="secondary"; edit.textContent="Quản lý"; edit.onclick=()=>run(async()=>{const loading=editVideo(video); $("#editor-title").focus(); await loading;}); row.append(details,edit); list.append(row); }
  offset += page.length;
  more.hidden = videos.length <= videoPageSize;
  if (append && page.length && !list.closest("[hidden]")) {
    const firstNew = list.children[firstNewIndex];
    firstNew.querySelector("button").focus({preventScroll: true});
    firstNew.scrollIntoView({
      block: "start",
      behavior: window.matchMedia("(prefers-reduced-motion: reduce)").matches ? "auto" : "smooth",
    });
  }
  if(!offset) list.textContent="Chưa có video phù hợp.";
}
async function editVideo(video) { selected=video.id; const id=video.id; const form=$("#video-form"); for(const key of ["title","description","category","cefr_level","duration_seconds"]) form.elements[key].value=video[key] ?? ""; $("#editor-title").textContent="Quản lý video"; $("#save-video").textContent="Lưu thông tin"; $("#cancel-edit").hidden=false; $("#assets").hidden=false; $("#summary").value=""; $("#key-points").value=""; $("#save-summary").disabled=true; document.querySelectorAll('#assets input[type="file"]').forEach(input=>input.value=""); try { const summary=await request(`/admin/videos/${id}/summary`); if(selected!==id)return; $("#summary").value=summary.summary_text||""; $("#key-points").value=(summary.key_points||[]).join("\n"); $("#save-summary").disabled=false; } catch(error) { if(selected!==id)return; if(error.status===404) {$("#save-summary").disabled=false;} else {notice("Không tải được tóm tắt; chưa thể lưu để tránh ghi đè. " + error.message);} } }
function clearEditor() { selected=null; $("#video-form").reset(); $("#editor-title").textContent="Thêm video"; $("#save-video").textContent="Tạo bản nháp"; $("#cancel-edit").hidden=true; $("#assets").hidden=true; }
async function run(action) { notice(""); try { await action(); } catch(error) { notice(error.message || "Không thể kết nối máy chủ."); } }
$("#login-form").onsubmit = event => {
  event.preventDefault();
  const form = event.currentTarget;
  const button = form.querySelector("button");
  button.disabled = true;
  run(async () => {
    try {
      const body = new URLSearchParams({username: form.email.value, password: form.password.value});
      const result = await request("/users/login", {
        method: "POST", headers: {"Content-Type": "application/x-www-form-urlencoded"}, body,
      });
      token = result.access_token;
      await openPage();
      form.reset();
      $("#login-panel").hidden = true;
      $("#dashboard").hidden = false;
      $("#logout").hidden = false;
      $(".admin-nav").hidden = false;
      updateBackToTop();
    } catch (error) {
      signOut();
      throw error;
    } finally {
      button.disabled = false;
    }
  });
};
$("#logout").onclick=()=>{signOut();notice("");};
$("#refresh").onclick = () => run(loadVideos);
$("#refresh-overview").onclick = () => run(loadOverview);
$("#more").onclick=()=>run(()=>loadVideos(true));
let searchTimer; $("#search").oninput=()=>{clearTimeout(searchTimer);searchTimer=setTimeout(()=>run(()=>loadVideos()),300);};
$("#status-filter").onchange=()=>run(()=>loadVideos());
$("#cancel-edit").onclick=clearEditor;
$("#video-form").onsubmit=event=>{event.preventDefault();run(async()=>{const f=event.currentTarget.elements; const payload={title:f.title.value.trim(),description:f.description.value.trim()||null,category:f.category.value.trim()||null,cefr_level:f.cefr_level.value||null,duration_seconds:f.duration_seconds.value ? Number(f.duration_seconds.value) : null}; const saved=await request(selected ? `/admin/videos/${selected}` : "/admin/videos",jsonOptions(selected?"PATCH":"POST",payload)); await editVideo(saved); await loadVideos(); notice("Đã lưu. Tiếp tục tải tệp cho video này.");});};
document.querySelectorAll("[data-upload]").forEach(button=>button.onclick=()=>run(async()=>{if(!selected) throw new Error("Hãy chọn video trước."); const type=button.dataset.upload; const file=$(`#${type}-file`).files[0]; if(!file) throw new Error("Hãy chọn tệp trước khi tải lên."); const data=new FormData(); data.append("file",file); button.disabled=true; try {await request(`/admin/videos/${selected}/upload-${type}`,{method:"POST",body:data}); notice(`Đã tải ${type} thành công.`);} finally {button.disabled=false;} }));
$("#save-summary").onclick=()=>run(async()=>{const key_points=$("#key-points").value.split("\n").map(s=>s.trim()).filter(Boolean); if(!key_points.length) throw new Error("Hãy nhập ít nhất một ý chính."); await request(`/admin/videos/${selected}/summary`,jsonOptions("PUT",{summary_text:$("#summary").value.trim()||null,key_points,source:"manual"})); notice("Đã lưu tóm tắt.");});
$("#publish").onclick=()=>run(async()=>{await request(`/admin/videos/${selected}/publish`,{method:"POST"}); await loadVideos();notice("Đã xuất bản video.");});
$("#archive").onclick=()=>{if(!selected||!window.confirm("Lưu trữ video này? Video sẽ không còn hiển thị trong thư viện công khai."))return; run(async()=>{await request(`/admin/videos/${selected}/status`,jsonOptions("PATCH",{status:"archived"}));await loadVideos();notice("Đã lưu trữ video.");});};
const deleteDraft=document.createElement("button");deleteDraft.type="button";deleteDraft.className="secondary";deleteDraft.textContent="Xóa bản nháp";$("#archive").after(deleteDraft);deleteDraft.onclick=()=>{if(!selected||!window.confirm("Xóa bản nháp này? Tệp Blob được giữ lại để có thể khôi phục thủ công."))return;run(async()=>{await request(`/admin/videos/${selected}/draft`,{method:"DELETE"});clearEditor();await loadVideos();notice("Đã xóa bản nháp.");});};
function tableBody(container, label, headings, append) {
  if (append && container.querySelector("tbody")) return container.querySelector("tbody");
  const scroll = document.createElement("div");
  scroll.className = "table-scroll";
  scroll.tabIndex = 0;
  scroll.setAttribute("aria-label", label);
  const table = document.createElement("table");
  const header = table.createTHead().insertRow();
  for (const heading of headings) {
    const cell = document.createElement("th");
    cell.scope = "col";
    cell.textContent = heading;
    header.append(cell);
  }
  const body = table.createTBody();
  scroll.append(table);
  container.replaceChildren(scroll);
  return body;
}

function addTableRow(table, ...values) {
  const row = table.insertRow();
  for (const value of values) {
    const cell = row.insertCell();
    if (value instanceof Node) cell.append(value);
    else cell.textContent = value;
  }
  return row;
}

function collectionRow(title, detail) { const row=document.createElement("div");row.className="collection-row";const strong=document.createElement("strong");strong.textContent=title;const small=document.createElement("small");small.textContent=detail;row.append(strong,document.createElement("br"),small);return row; }
async function loadUserActivity(append) {
  if (append && userPageLoading) return;
  const generation = append ? userGeneration : ++userGeneration;
  userPageLoading = true;
  if(!append) userOffset=0;
  const params=new URLSearchParams({q:$("#user-search").value.trim(),limit:"50",skip:String(userOffset)}); if($("#user-status").value)params.set("account_status",$("#user-status").value);if($("#user-recent").value)params.set("recent_days",$("#user-recent").value);
  let data;
  try { data=await request("/admin/user-activity?"+params); }
  finally { if (generation === userGeneration) userPageLoading=false; }
  if (generation !== userGeneration) return;
  let panel=$("#user-activity-stats");
  if(!panel){panel=document.createElement("div");panel.id="user-activity-stats";panel.className="activity-summary";$("#user-search").closest("label").before(panel);}
  panel.replaceChildren();
  const intro=document.createElement("p");intro.textContent="Người có hoạt động học: xem video, lưu/ôn từ hoặc làm quiz. Không phải số người đang online.";panel.append(intro);
  const metrics=document.createElement("div");metrics.className="stats";
  for(const [key,label] of [["active_24h","24 giờ qua"],["active_7d","7 ngày qua"],["active_30d","30 ngày qua"]]){const card=document.createElement("div");card.className="stat";const strong=document.createElement("strong");strong.textContent=data[key];const span=document.createElement("span");span.textContent=label;card.append(strong,span);metrics.append(card);}panel.append(metrics);
  const list = $("#users-list");
  if (data.users.length) {
    const table = tableBody(list, "Danh sách người dùng",
      ["Tài khoản", "Trạng thái", "Hoạt động gần nhất", "Chi tiết"], append);
    for (const user of data.users) {
      const last = user.last_activity ? quizDate.format(new Date(user.last_activity)) : "Chưa có hoạt động";
      const account = collectionRow(user.email, user.display_name || "Chưa có tên");
      const button = document.createElement("button");
      button.className = "secondary";
      button.textContent = "Xem chi tiết";
      button.setAttribute("aria-label", "Xem chi tiết " + user.email);
      button.onclick = () => run(async () => {
        const detail = await request(`/admin/users/${user.id}/details`);
        const info = document.createElement("p");
        const registered = detail.created_at ? quizDate.format(new Date(detail.created_at)) : "—";
        info.textContent = `Đăng ký ${registered} · ${detail.videos_completed} video · ${detail.words_saved} từ · ${detail.reviews} lượt ôn`;
        button.replaceWith(info);
      });
      addTableRow(table, account, (user.is_active ? "Hoạt động" : "Đã khóa") + " · " +
        (user.email_verified ? "Đã xác minh" : "Chưa xác minh"), last, button);
    }
  }
  userOffset+=data.users.length;if(!userOffset)list.textContent="Không có tài khoản phù hợp.";
  let more=$("#more-users");if(!more){more=document.createElement("button");more.id="more-users";more.className="secondary";more.textContent="Tải thêm người dùng";more.onclick=()=>run(()=>loadUserActivity(true));list.after(more);}more.hidden=data.users.length<50;
}
$("#load-users").onclick=()=>run(()=>loadUserActivity(false));
const videoFilters=document.createElement("div");videoFilters.className="row";videoFilters.innerHTML='<label>Trình độ<select id="video-level"><option value="">Tất cả</option><option>A1</option><option>A2</option><option>B1</option><option>B2</option><option>C1</option><option>C2</option></select></label><label>Danh mục<input id="video-category" placeholder="Nhập danh mục chính xác"></label>';$("#video-list").before(videoFilters);$("#video-level").onchange=()=>run(()=>loadVideos());$("#video-category").onchange=()=>run(()=>loadVideos());
const userFilters=document.createElement("div");userFilters.className="row";userFilters.innerHTML='<label>Trạng thái<select id="user-status"><option value="">Tất cả</option><option value="active">Hoạt động</option><option value="inactive">Đã khóa</option></select></label><label>Hoạt động gần đây<select id="user-recent"><option value="">Tất cả</option><option value="1">24 giờ</option><option value="7">7 ngày</option><option value="30">30 ngày</option></select></label>';$("#load-users").before(userFilters);
const insights=document.createElement("section");insights.className="card distribution";insights.innerHTML='<h2>Xu hướng 14 ngày</h2><p>Người đăng ký và người đạt điều kiện chuỗi ôn tập theo ngày, giờ Việt Nam.</p><div id="trend-list"></div><h2>Cảnh báo bản nháp</h2><p>Kiểm tra thông tin đã lưu; không xác nhận sự tồn tại của file trên Blob.</p><div id="warnings-list"></div>';$("#learning-stats").after(insights);
async function loadTrends(){const data=await request('/admin/trends?days=14');const list=$("#trend-list");list.replaceChildren();for(const day of data.days){const row=document.createElement("div");row.className="distribution-row";const label=document.createElement("span");label.textContent=day.date;const bar=document.createElement("progress");bar.max=Math.max(1,...data.days.map(d=>Math.max(d.registrations,d.streak_learners)));bar.value=day.streak_learners;const number=document.createElement("span");number.textContent=`${day.streak_learners} học / ${day.registrations} mới`;row.append(label,bar,number);list.append(row);}}
async function loadWarnings(){const data=await request('/admin/video-warnings');const list=$("#warnings-list");list.replaceChildren();const missing=data.filter(v=>v.missing.length);for(const video of missing)list.append(collectionRow(video.title,"Thiếu: "+video.missing.join(", ")));if(!missing.length)list.textContent="Không có bản nháp thiếu thông tin trong 50 video gần nhất.";}
async function loadDictionary() {
  const query = new URLSearchParams({q: $("#dictionary-search").value.trim(), limit: "50"});
  const list = $("#dictionary-list");
  list.textContent = "Đang tải từ điển…";
  let data;
  try { data = await request("/admin/dictionary?" + query); }
  catch (error) { list.textContent = "Không tải được từ điển."; throw error; }
  if (!data.length) {
    list.textContent = "Không có từ phù hợp.";
    return;
  }
  const table = tableBody(list, "Danh sách từ vựng",
    ["Từ", "Định nghĩa tiếng Anh", "Nghĩa tiếng Việt", "Thao tác"]);
  for (const word of data) {
    const english = document.createElement("textarea");
    english.rows = 2;
    english.value = word.definition || "";
    english.setAttribute("aria-label", "Định nghĩa tiếng Anh của " + word.lemma);
    const vietnamese = document.createElement("textarea");
    vietnamese.rows = 2;
    vietnamese.value = word.vietnamese_definition || "";
    vietnamese.setAttribute("aria-label", "Nghĩa tiếng Việt của " + word.lemma);
    const actions = document.createElement("div");
    actions.className = "table-actions";
    const save = document.createElement("button");
    save.textContent = "Lưu nghĩa";
    save.onclick = () => run(async () => {
      await request(`/admin/dictionary/${word.id}`, jsonOptions("PATCH", {
        definition: english.value.trim() || null,
        vietnamese_definition: vietnamese.value.trim() || null,
      }));
      notice(`Đã lưu từ ${word.lemma}.`);
    });
    const remove = document.createElement("button");
    remove.className = "secondary";
    remove.textContent = "Xóa từ";
    remove.onclick = () => {
      if (!window.confirm(`Xóa từ ${word.lemma}?`)) return;
      run(async () => {
        await request(`/admin/dictionary/${word.id}`, {method: "DELETE"});
        await loadDictionary();
        notice("Đã xóa từ.");
      });
    };
    actions.append(save, remove);
    addTableRow(table, collectionRow(word.lemma, word.part_of_speech || "—"), english, vietnamese, actions);
  }
}
$("#load-dictionary").onclick=()=>run(loadDictionary);
const addWord=document.createElement("form");addWord.innerHTML='<label>Thêm từ mới<input name="lemma" maxlength="150" required></label><label>Nghĩa tiếng Việt<textarea name="meaning" rows="2"></textarea></label><button type="submit">Thêm vào từ điển</button>';$("#dictionary-search").closest("label").before(addWord);addWord.onsubmit=event=>{event.preventDefault();run(async()=>{const f=event.currentTarget.elements;await request("/admin/dictionary",jsonOptions("POST",{lemma:f.lemma.value.trim(),vietnamese_definition:f.meaning.value.trim()||null}));addWord.reset();await loadDictionary();notice("Đã thêm từ mới.");});};
const quizPageSize = 25;
const quizNumber = new Intl.NumberFormat("vi-VN", {maximumFractionDigits: 1});
const quizDate = new Intl.DateTimeFormat("vi-VN", {
  dateStyle: "short", timeStyle: "short", timeZone: "Asia/Ho_Chi_Minh",
});
let quizGeneration = 0;
let quizOffset = 0;
let quizFilters = new URLSearchParams();
async function loadQuiz(skip = 0) {
  const generation = ++quizGeneration;
  const params = new URLSearchParams(quizFilters);
  params.set("limit", String(quizPageSize));
  params.set("skip", String(skip));
  $("#quiz-state").textContent = "Đang tải lịch sử…";
  $("#quiz-prev").disabled = $("#quiz-next").disabled = true;
  try {
    const data = await request("/admin/quiz-report?" + params);
    if (generation !== quizGeneration) return;
    if (skip && skip >= data.total) return loadQuiz(Math.max(0, Math.floor((data.total - 1) / quizPageSize) * quizPageSize));
    quizOffset = skip;
    const metrics = [
      ["Lượt làm", quizNumber.format(data.total)],
      ["Người tham gia", quizNumber.format(data.participants)],
      ["Tỷ lệ đúng trung bình", data.average_accuracy == null ? "—" : quizNumber.format(data.average_accuracy) + "%"],
    ];
    $("#quiz-stats").replaceChildren(...metrics.map(([label, value]) => {
      const card = document.createElement("div");
      card.className = "stat";
      const amount = document.createElement("strong");
      amount.textContent = value;
      const caption = document.createElement("span");
      caption.textContent = label;
      card.append(amount, caption);
      return card;
    }));
    $("#quiz-list").replaceChildren(...data.items.map(attempt => {
      const row = document.createElement("tr");
      const values = [attempt.email, attempt.score + "/" + attempt.total_questions,
        attempt.accuracy == null ? "—" : quizNumber.format(attempt.accuracy) + "%",
        attempt.submitted_at ? quizDate.format(new Date(attempt.submitted_at)) : "—"];
      values.forEach(value => { row.insertCell().textContent = value; });
      return row;
    }));
    $("#quiz-state").textContent = data.total ? "" : "Không có lượt làm phù hợp.";
    $("#quiz-range").textContent = data.total ? `${skip + 1}–${skip + data.items.length} / ${data.total} lượt` : "0 lượt";
    $("#quiz-prev").disabled = skip === 0;
    $("#quiz-next").disabled = skip + data.items.length >= data.total;
  } catch (error) {
    if (generation !== quizGeneration) return;
    $("#quiz-list").replaceChildren();
    $("#quiz-stats").replaceChildren();
    $("#quiz-range").textContent = "";
    $("#quiz-state").textContent = "Không tải được lịch sử. Hãy thử lại.";
    throw error;
  }
}
$("#quiz-filter").onsubmit = event => {
  event.preventDefault();
  const from = $("#quiz-from").value;
  const to = $("#quiz-to").value;
  if (from && to && from > to) {
    $("#quiz-state").textContent = "Ngày bắt đầu phải trước hoặc bằng ngày kết thúc.";
    return;
  }
  quizFilters = new URLSearchParams({q: $("#quiz-email").value.trim(), order: $("#quiz-order").value});
  if (from) quizFilters.set("from_date", from);
  if (to) quizFilters.set("to_date", to);
  run(() => loadQuiz());
};
$("#quiz-prev").onclick = () => run(() => loadQuiz(Math.max(0, quizOffset - quizPageSize)));
$("#quiz-next").onclick = () => run(() => loadQuiz(quizOffset + quizPageSize));

const pages = new Map([
  ["stats", loadOverview], ["video-list", loadVideos], ["users-list", () => loadUserActivity(false)],
  ["dictionary-list", loadDictionary], ["quiz-list", () => loadQuiz(quizOffset)],
]);
async function openPage() {
  if (!token) return;
  const hash = location.hash.slice(1);
  const page = pages.has(hash) ? hash : "stats";
  for (const panel of document.querySelectorAll("[data-page]")) panel.hidden = panel.dataset.page !== page;
  for (const link of document.querySelectorAll(".admin-nav a")) {
    if (link.hash === "#" + page) link.setAttribute("aria-current", "page");
    else link.removeAttribute("aria-current");
  }
  const panel = document.querySelector(`[data-page="${page}"]`);
  $("#message").textContent = "Đang tải dữ liệu…";
  try { await pages.get(page)(); }
  finally {
    if ($("#message").textContent === "Đang tải dữ liệu…") notice("");
  }
  if (!$("#dashboard").hidden && !panel.hidden) panel.querySelector("h2")?.focus({preventScroll: true});
}
document.querySelectorAll("[data-page] h2").forEach(heading => heading.tabIndex = -1);
window.addEventListener("hashchange", () => run(openPage));
document.querySelectorAll(".admin-nav a").forEach(link => link.addEventListener("click", () => {
  if (link.hash === location.hash) run(openPage);
}));

const backToTop = $("#back-to-top");
function updateBackToTop() {
  backToTop.hidden = !token || window.scrollY < 320;
}
window.addEventListener("scroll", updateBackToTop, {passive: true});
backToTop.addEventListener("click", () => {
  const heading = document.querySelector("[data-page]:not([hidden]) h2");
  heading?.focus({preventScroll: true});
  const reduceMotion = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  window.scrollTo({top: 0, behavior: reduceMotion ? "auto" : "smooth"});
});
