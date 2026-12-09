"use strict";
const tagEditor = document.createElement("div");
const tagLabel = document.createElement("label");
tagLabel.textContent = "Chủ đề (tối đa 3, ngăn cách bằng dấu phẩy)";
const tagInput = document.createElement("input");
tagInput.placeholder = "Ví dụ: Sức khỏe, Khoa học"; tagInput.maxLength = 122; tagInput.disabled = true;
tagLabel.append(tagInput);
const saveTags = document.createElement("button");
saveTags.type = "button"; saveTags.textContent = "Lưu chủ đề"; saveTags.className = "secondary"; saveTags.disabled = true;
tagEditor.append(tagLabel, saveTags); $("#assets").prepend(tagEditor);
const editVideoBeforeTags = editVideo;
editVideo = async video => {
  const task = editVideoBeforeTags(video), id = video.id;
  tagInput.value = ""; tagInput.disabled = true; saveTags.disabled = true;
  try {
    const result = await request(`/admin/videos/${id}/tags`);
    if (selected === id) { tagInput.value = result.tags.join(", "); tagInput.disabled = false; saveTags.disabled = false; }
  } catch (error) { if (selected === id) notice("Không tải được chủ đề: " + error.message); }
  await task;
};
saveTags.onclick = () => run(async () => {
  const id = selected; if (!id || tagInput.disabled) return;
  const tags = tagInput.value.split(",").map(x => x.trim()).filter(Boolean);
  if (tags.length > 3) throw new Error("Mỗi video chỉ được có tối đa 3 chủ đề.");
  await request(`/admin/videos/${id}/tags`, jsonOptions("PUT", {tags}));
  if (selected === id) notice("Đã lưu chủ đề video.");
});
