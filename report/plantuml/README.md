# Biểu đồ PlantUML của Scoreboard

Tệp `style.puml` quy định màu sắc và kiểu chữ chung. Mỗi tệp `.puml` còn lại tương ứng với một hình cùng tên trong báo cáo. Các tệp `uc*` mô tả ca sử dụng, `uml-class-*` mô tả lớp và `uml-seq-*` mô tả trình tự tương tác. Báo cáo dùng trực tiếp các tệp PDF đã xuất.

## Dựng lại hình sau khi sửa

Mở PowerShell trong thư mục chứa tệp này. Cần Java, PlantUML (bản đã dùng là 1.2024.3), Graphviz, phông Arial và Node.js. Thay đường dẫn tới tệp JAR ở dòng đầu.

```powershell
$jar = 'C:\Tools\plantuml.jar'
$diagrams = (Get-ChildItem -Filter '*.puml' | Where-Object Name -ne 'style.puml').Name
java -jar $jar -charset UTF-8 -tsvg -nometadata -failfast2 $diagrams
if ($LASTEXITCODE -ne 0) { throw 'Kiểm tra lại cú pháp PlantUML' }
```

Nếu chưa có Playwright và Chromium, chạy hai lệnh sau một lần.

```powershell
npm.cmd install --no-save playwright
npx.cmd playwright install chromium
```

Chạy `node render.cjs` để chuyển các SVG mới sang PDF và ghép 12 hình lớp thành `../Classes-Scoreboard.pdf`. Trong gói LaTeX, biên dịch báo cáo từ thư mục cha để cập nhật mục lục và số trang.

```powershell
Set-Location ..
foreach ($pass in 1..3) {
    pdflatex -interaction=nonstopmode -halt-on-error 'Bao cao Project 3.tex'
    if ($LASTEXITCODE -ne 0) { break }
}
```
