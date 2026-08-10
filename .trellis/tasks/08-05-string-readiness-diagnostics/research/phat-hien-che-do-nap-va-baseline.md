# Nghiên cứu: Phát hiện chế độ nạp và xác lập baseline dòng nạp bù

- **Trạng thái tài liệu**: nguồn thiết kế chuẩn đang hoạt động cho mode dòng điện,
  phát hiện `Float/Boost` và baseline dòng nạp bù.
- **Quy tắc đồng bộ bắt buộc**: mọi lần sửa code, cấu hình, API, database, UI,
  alarm, test hoặc quyết định sản phẩm liên quan phải cập nhật tài liệu này trong
  cùng một thay đổi. Không báo hoàn tất nếu code và tài liệu chưa đồng bộ.
- **Truy vấn**: Đọc lại toàn bộ tài liệu VRLA được cấp quyền, đối chiếu báo cáo khoảng trống và mã nguồn hiện tại để làm rõ cách nhận biết `Float`/`Boost`, điều kiện dùng giá trị `<100 mA` làm baseline và mô hình trạng thái an toàn.
- **Phạm vi**: hỗn hợp — tài liệu DOCX/PDF được cấp quyền và mã nguồn/cấu hình nội bộ.
- **Ngày**: 2026-08-07.
- **Nguồn chuẩn**: `/home/shou/Documents/ATEnergy/BMS/docs/QT quan ly vong doi accu VRLA-ver_2.docx`.
- **Bản đối chiếu**: `.trellis/tasks/08-05-string-readiness-diagnostics/research/vrla-lifecycle-guide-gap-analysis.md`.

## Kết luận trung tâm

MaxiEMS hiện có dòng giàn từ TC, nhiệt độ môi trường, điện áp từng cell/tổng giàn, SoC và cơ chế chặn dữ liệu chưa sẵn sàng/cũ; tuy nhiên **không có phản hồi chế độ `Float`/`Boost` hoặc điện áp/dòng đầu ra độc lập của tủ nạp**. Vì vậy, độ lớn dòng điện đơn lẻ không thể phân biệt tin cậy `Float` với `Boost`: dòng `Boost` có thể giảm rất nhỏ khi gần đầy, còn dòng `Float` có thể tăng do bất thường, tải hoặc chuyển tiếp. Hơn nữa, TC hiện có bước biểu diễn `0,1 A`, nên không đủ để chứng minh một phép đo nghiêm ngặt `<100 mA`.

Giá trị `<100 mA` chỉ được đề bạt thành baseline nghiệm thu khi thuộc đúng quy trình §8: ắc quy mới hoặc lưu kho trên một năm, đã hoàn thành nạp lần đầu, xả xác định dung lượng, nạp tăng cường lại 4–8 giờ, sau đó phụ nạp đến đầy; chế độ phải được xác nhận, dữ liệu phải đầy đủ/tươi, dụng cụ đo đủ độ phân giải và người có thẩm quyền phê duyệt. Các ngưỡng khoảng `50 mA/100 Ah`, `<200 mA`, `300 mA` là các mốc vận hành/kiểm tra khác nhau, không phải các cách viết thay thế cho baseline `<100 mA`.

## Nhật ký quyết định đã chốt

| Ngày | Quyết định | Trạng thái |
|---|---|---|
| 2026-08-07 | Giả định có cảm biến dòng đủ độ phân giải/sai số để xác nhận nghiêm ngặt `<100 mA`. | Đã chốt |
| 2026-08-07 | Quy ước miền mặc định: dòng nạp âm (`Icharged < 0`), dòng xả dương (`Idischarged > 0`). Raw sensor được giữ riêng; adapter dùng `AS_IS/INVERTED` nếu cần nhưng không đổi dấu miền. | Đã chốt |
| 2026-08-07 | Thời gian vào/thoát mode và cửa sổ ổn định baseline phải cấu hình được, không hardcode. Dòng phải giữ đúng dấu liên tục; đổi dấu, vào deadband, stale hoặc mất quality sẽ reset bộ đếm. | Đã chốt |
| 2026-08-07 | Dấu dòng chỉ phân biệt nạp/xả; chưa chốt nguồn có thẩm quyền để phân biệt `Float` và `Boost`. | Chờ quyết định |

## 1. Thuật ngữ phải dùng nhất quán

| Thuật ngữ | Nghĩa trong tài liệu | Cách dùng trong thiết kế dữ liệu |
|---|---|---|
| **Nạp bù / nạp thả nổi (`Float`)** | Duy trì điện áp để bù tự xả khi vận hành bình thường. §3 viết: “điện áp nạp bổ sung trong khi vận hành bình thường để bù lại sự tự xả”. | Tên chuẩn cho chế độ duy trì. `NAP_BU_ON_DINH` chỉ được dùng sau khi có đủ bằng chứng chế độ và ổn định. |
| **Phụ nạp** | Tài liệu dùng ở §5.4, §8–§11 trong cùng ngữ cảnh duy trì sau `Boost`; §8(6) nói vận hành “ở chế độ phụ nạp”, §9 mô tả dòng duy trì rất nhỏ. | Xem là cách gọi đồng nghĩa theo ngữ cảnh của tài liệu với nạp bù/`Float`, không tạo một chế độ thứ ba. |
| **Nạp tăng cường (`Boost`)** | §3: “nạp nhanh với dòng nạp lớn để sạc đầy ắc quy trong thời gian ngắn”; §5.4 yêu cầu chỉ dùng khi bảo dưỡng và để `OFF` trong vận hành bình thường. | Chế độ khác `Float`, có mục tiêu điện áp và hệ số bù nhiệt khác. Không suy ra chỉ từ dòng lớn. |
| **Nạp lần đầu** | Chuỗi công việc nghiệm thu cho ắc quy mới hoặc lưu kho trên một năm: nạp 12–14 giờ, xả xác định dung lượng, nạp lại, xác lập các baseline rồi mới đưa vào sử dụng. | Là quy trình có nhiều trạng thái, không phải tên khác của `Boost`. |
| **“Nạp phụ tải”** | Không tìm thấy cụm này trong nội dung DOCX đã trích xuất. Tài liệu có hai cụm khác nhau là **“phụ nạp”** và **“phụ tải”**. | Không dùng làm tên chế độ vì dễ trộn “phụ nạp” với “tải”. Nếu gặp trong yêu cầu/UI, phải hỏi lại người lập yêu cầu muốn nói `Float` hay cấp điện cho tải. |

## 2. Tham chiếu chính xác từ tài liệu hướng dẫn

Số trang dưới đây là **trang PDF A4 25 trang do LibreOffice 24.2 kết xuất**, được kiểm tra với nhãn chân trang `Trang n/25`; không suy đoán theo mục lục. Bản kết xuất có một trang 15 và một trang 18 gần như trống, nên §8 thực tế xuất hiện ở trang kết xuất 16 và §10 ở trang 19, khác số bắt đầu ghi trong mục lục.

| Nội dung | Vị trí đã xác minh | Nội dung trung thành |
|---|---|---|
| Định nghĩa `Vfloat`, `Vboost`, chiều dòng | §3, trang kết xuất 5/25 | `Vfloat` bù tự xả trong vận hành bình thường; `Vboost` nạp nhanh. Dòng nạp quy ước âm, dòng xả quy ước dương. |
| Dải thông số nhà sản xuất | §5.4, Bảng 4, trang 10/25 | Vision CL-200: `Float 2,20–2,30 V/cell`, hệ số `-3,3 mV/°C`; `Boost 2,40–2,45 V/cell`, hệ số `-5 mV/°C`, dòng tối đa 40 A. K&V MSB-200 có các dải riêng. |
| Bù nhiệt và ví dụ 106 cell | §5.4, Bảng 5, trang 11/25 | Công thức `V_t = V_25°C + K(t−25)`; khoảng `K=-3 mV/°C` cho `Float`, `K=-5 mV/°C` cho `Boost`. Bảng cho mục tiêu từng cell và tổng 106 cell ở 10, 25, 30, 35, 40 °C. |
| Đồ thị điện áp nạp theo nhiệt độ | §5.4, đồ thị “Điện áp nạp và tuổi thọ ắc quy theo nhiệt độ vận hành”, trang 11/25 | Các dải `cycle use` và `standby use` cùng giảm khi nhiệt độ tăng; đồ thị củng cố yêu cầu bù nhiệt nhưng không thay thế setpoint theo model nhà sản xuất. |
| Vận hành bình thường | §5.4, trang 11/25 | “chế độ nạp tăng cường (Boost) chỉ được sử dụng trong các lần bảo dưỡng ắc quy và ở vị trí OFF trong vận hành bình thường”. |
| Hồ sơ thông số nạp | §6, trang 12/25 | Hồ sơ tài sản phải lưu `Float voltage`, `Boost/equalize voltage` và `Current limit`; đây là setpoint cấu hình, không phải phản hồi mode thực tế. |
| Nạp lần đầu | §8, trang 16/25 | Ắc quy mới hoặc lưu kho trên một năm: nạp 12–14 giờ; ví dụ đặt `Vboost=251 V`, giới hạn 40 A; khi đạt mức tăng cường thì chuyển sang `Vfloat=236 V`; sau đó làm nguội/kiểm tra và xả xác định dung lượng. |
| Nạp lại và baseline | §8(5)–(6), trang 16/25 | “nạp tăng cường lại với thời gian 4-8h, sau đó phụ nạp đến khi đầy”; trong khi phụ nạp đo nội trở, dòng nạp bù “`<100 mA với ắc quy mới, đã được nạp đầy`”, midpoint và ripple trước/sau nối tải. |
| Dòng nạp bù bình thường | §9, trang 17/25 | Khi phụ nạp và nối tải, dòng duy trì “khoảng `50 mA /100Ah`” để bù tự xả. Khi cao hơn ba lần, ghi cụ thể `(300 mA)`, phải kiểm tra cảnh báo BMS, đối chiếu điện áp giàn/thanh cái, nhiệt độ và dòng rò. |
| Sơ đồ hệ thống DC | §9, Hình 2, trang 17/25 | Sơ đồ có hai tủ nạp, hai giàn 200 Ah, BMS, cầu chì, thanh cái/bộ liên lạc và tải phân phối. Sơ đồ giải thích vì sao dòng giàn không đồng nhất với dòng output tủ nạp hoặc dòng tải và vì sao cần phản hồi topology; hình không định nghĩa channel phần mềm. |
| Kiểm tra định kỳ | §10, trang 19/25 | Hàng tháng, trong khi phụ nạp: dòng nạp bù `<200 mA` và câu “không quá 30% dòng điện nạp bù của lần đo trước”; sáu tháng kiểm tra thêm SOC, thành phần AC/ripple và SOH; hàng năm kiểm tra điện trở liên kết. Đánh giá dung lượng sáu tháng/lần, bảo dưỡng 12–18 tháng/lần. |
| Nạp lại sau thử xả | Cuối §11, trang 20/25 | Sau xả: nạp tăng cường, tủ nạp tự chuyển sang phụ nạp đến đầy, kiểm tra chênh với `Vfloat <1%`, rồi vận hành phụ nạp. |
| Baseline Report của BMS | §14, trang 23/25 | Báo cáo lần đầu gồm string/midpoint/cell voltage, float current, charger output, nhiệt độ cell/môi trường, SOH ban đầu, nội trở khi đầy và dung lượng đến cut-off. |
| Giám sát chế độ và cảnh báo | §14, trang 24–25/25, Bảng 8 | Phải ghi các dòng `Float`, giàn, xả, nạp lại mỗi 5 phút hoặc khi có xả/nạp lại; giám sát phụ nạp; cảnh báo `Float charge OC >300 mA` và quá dòng nạp `0,2C`. |

### 2.1 Xác định “đã nạp đầy” theo tài liệu

Tài liệu mô tả **bằng quy trình**, không cung cấp một thuật toán chỉ dựa vào SoC hoặc một ngưỡng dòng kết thúc nạp. Trong §8, trạng thái đầy là kết quả của nạp lần đầu 12–14 giờ, chuyển `Boost` sang `Float`, rồi sau thử xả phải `Boost` lại 4–8 giờ và “phụ nạp đến khi đầy”. Cuối §11 cũng yêu cầu `Boost`, tự chuyển sang phụ nạp đến đầy và kiểm tra điện áp so với `Vfloat`.

Do đó, không được coi riêng `SoC=100%`, điện áp chạm `Vfloat`, hoặc dòng nhỏ là bằng chứng đầy theo hướng dẫn. Bằng chứng tin cậy cần gồm lịch sử quy trình nạp, chế độ tủ nạp, thời gian, mục tiêu điện áp đã bù nhiệt và trạng thái ổn định; nếu không có phản hồi tủ nạp thì cần xác nhận thủ công có ký nhận.

## 3. Phân biệt bốn mốc dòng điện

| Mốc | Bối cảnh | Ý nghĩa đúng | Không được hiểu thành |
|---|---|---|---|
| **`<100 mA`** | §8(5), trang 16/25 | Điều kiện phép đo baseline dòng nạp bù cho **ắc quy mới, đã nạp đầy**, trong giai đoạn phụ nạp sau chu trình nghiệm thu. Dấu miền theo §3 phải là âm; khi so ngưỡng dùng trị tuyệt đối sau khi đã xác nhận chiều. | Ngưỡng cảnh báo vận hành chung; giá trị tự động thay baseline cũ; hoặc bằng chứng duy nhất rằng ắc quy đã đầy. |
| **Khoảng `50 mA/100 Ah`** | §9, trang 17/25 | Mức dòng duy trì vận hành bình thường có tỷ lệ theo dung lượng. Với 200 Ah, phép nhân cho khoảng 100 mA. | Baseline bắt buộc cho mọi dung lượng hoặc sai số chấp nhận của cảm biến. |
| **`<200 mA` và câu 30%** | §10, trang 19/25 | Tiêu chí kiểm tra hàng tháng trong khi phụ nạp. Câu “không quá 30% dòng ... lần đo trước” mơ hồ: nghĩa đen là không vượt 30% của lần trước, nhưng có thể tác giả muốn nói không tăng quá 30%. | Công thức cảnh báo có thể mã hóa ngay khi chưa được chủ tài liệu xác nhận. |
| **`>300 mA`** | §9 trang 17/25 và Bảng 8 trang 25/25 | Mốc điều tra/cảnh báo quá dòng nạp bù, đi kèm đối chiếu BMS, điện áp thanh cái và nhiệt độ. | Chứng cứ rằng tủ đang ở `Boost`; `Float` bất thường cũng có thể vượt mốc này. |

Ranh giới `<100 mA` là nghiêm ngặt: phép đo đúng `100 mA` không thỏa. Dòng nạp bù của một giàn 200 Ah theo mức kinh nghiệm `50 mA/100 Ah` lại xấp xỉ 100 mA; đây không phải mâu thuẫn vì một bên là baseline nghiệm thu cho ắc quy mới/đầy, bên kia là mức vận hành bình thường ước lượng.

### 3.1 Ma trận giá trị bắt buộc cho báo cáo xả/nạp lần đầu (§8)

| Giai đoạn | Giá trị/yêu cầu trong hướng dẫn | Hợp đồng báo cáo |
|---|---|---|
| Điều kiện áp dụng | Ắc quy mới hoặc lưu kho trên một năm. | Lưu lý do commissioning, ngày sản xuất/lưu kho và người xác nhận. |
| Nạp lần đầu | Nạp `12–14 h`; ví dụ 106 cell đặt `Vboost=251 V`, giới hạn `40 A`, sau đó chuyển `Vfloat=236 V`. | Lưu thời gian thực, setpoint thực, giới hạn dòng, số cell, nhiệt độ và nguồn cấu hình; không hardcode 251/236 V. |
| Xả xác định dung lượng | Ví dụ `20 A × 10 h` hoặc `40 A × 5 h`; tính SoC mỗi `30 phút`; không xuống dưới cutoff nhà sản xuất, thường `1,8 V/cell` ở `0,1C10` hoặc `1,75 V/cell` ở `0,2C5`. | Lưu dòng có dấu, Ah tích phân, từng cell, SoC, khoảng lấy mẫu, cutoff được duyệt và lý do dừng. Software chỉ ghi/khuyến cáo dừng nếu không có I/O trip được chứng nhận. |
| Nạp lại | `Boost 4–8 h`, sau đó phụ nạp đến đầy. | Có trạng thái hậu xả và bằng chứng hoàn thành; một event kết thúc ở cutoff chưa phải hoàn tất quy trình. |
| Baseline khi đầy | Nội trở từng cell; dòng nạp bù nghiêm ngặt `<100 mA`; midpoint; ripple trước/sau nối tải. | Gói bằng chứng bất biến phải ghi phương pháp, đơn vị, quality, timestamp, dụng cụ và raw/domain current. TC bước 0,1 A không đủ tự xác nhận `<100 mA`. |
| Trở lại phục vụ | Nối lại tải và vận hành phụ nạp. | Lưu xác nhận thủ công/feedback topology, actor và thời điểm; không tuyên bố đã thao tác phần cứng nếu chỉ dừng ghi dữ liệu. |

Các giá trị `20 A/10 h`, `40 A/5 h`, `251 V`, `236 V` thuộc ví dụ 200 Ah/106 cell của tài liệu. Báo cáo phải lưu cả giá trị hướng dẫn tham chiếu và giá trị site đã được phê duyệt, nhưng logic runtime phải lấy số cell, dung lượng, cutoff, setpoint và hệ số nhiệt từ cấu hình tài sản.

### 3.2 Checklist BMS và quản lý vòng đời (§14)

Khả năng nền bắt buộc gồm: đo trực tiếp và giá trị tính; chu kỳ đo; timestamp sự kiện/giá trị; ngưỡng cao/thấp/cảnh báo lại cấu hình được; khuyến nghị xử lý; lưu dữ liệu; trend/phân tích; đầu ra IEC-104, Modbus, MQTT; và cảnh báo tại chỗ hoặc âm thanh/hình ảnh. Workflow phải bao phủ tài sản giàn/bank, hệ DC, hiệu chuẩn sensor/đồng hồ, nạp/xả lần đầu, nạp/xả định kỳ, chu kỳ/DOD, giám sát phụ nạp/trạng thái, suy giảm/mất cân bằng và nguy cơ nhiệt/áp/xả sâu/lỗi nạp.

Baseline Report §14 bắt buộc chứa: string/midpoint/cell voltage, float current, charger output, nhiệt độ từng cell tại cực âm và ambient, SoH ban đầu, nội trở từng cell khi đầy, và Ah của giàn khi xả đến cutoff. Báo cáo định kỳ bổ sung charging current và capacity/SoH ở mức xả `35–65%`. Các dòng Float, giàn, xả và nạp lại phải được ghi tối đa mỗi `5 phút` hoặc ngay khi có dòng xả/nạp lại.

| # | Tín hiệu §14 | Hiện trạng MaxiEMS | Khoảng trống cho report/runtime |
|---:|---|---|---|
| 1 | Battery voltage | Có | Historian/report provenance. |
| 2 | Midpoint voltage | Chưa có | Sensor hoặc manual evidence, history và alarm lệch >2 V. |
| 3 | Battery current | Có | Sửa hợp đồng dấu; lưu raw/domain/mapping. |
| 4 | Battery power | Chưa có | Tính `V×I` từ cùng snapshot, có sign/quality. |
| 5–7 | Min/max/average cell voltage | Có | Lưu theo event và historian. |
| 8–9 | Max/average cell resistance | Có live | Chụp baseline từng cell và provenance. |
| 10–12 | Ambient/max/average cell temperature | Có | Chụp từng cell và alarm chênh lệch. |
| 13 | Battery SoC | Có ước tính | Lưu method/version, chuỗi mỗi 30 phút khi xả. |
| 14 | Remaining discharge time | Chưa có | Chỉ tính khi method/load/capacity được duyệt. |
| 15 | Average battery SoH | Có ước tính nội trở | Phân biệt rõ resistance SoH với discharge-capacity SoH. |
| 16 | Minimum battery SoH | Có cell data, chưa aggregate | Thêm giá trị nhỏ nhất, cell ID và history. |

| # | Alarm §14 | Ngưỡng tài liệu | Quy tắc triển khai |
|---:|---|---|---|
| 1 | Low cell voltage | Thấp hơn trung bình `15%` | Tách khỏi cutoff tuyệt đối; cần xác nhận cách diễn đạt trước khi dùng làm safety trip. |
| 2 | High cell voltage | Cao hơn trung bình `15%` | Alarm mất cân bằng riêng, không thay ngưỡng tuyệt đối nhà sản xuất. |
| 3 | Battery voltage low | `<200 VDC` | Ví dụ hệ 220 VDC; cấu hình theo site, không hardcode. |
| 4 | Battery voltage high | `>242 VDC` | Ví dụ hệ 220 VDC; cấu hình theo site, không hardcode. |
| 5 | Cell resistance | `>25% baseline` | Cần baseline từng cell đã duyệt và version threshold. |
| 6 | Cell temperature | `>4°C` so với trung bình hoặc `>6°C` so với ambient | Dùng dữ liệu tươi/đủ cell; lưu điều kiện kích hoạt. |
| 7 | Float charge overcurrent | `>300 mA` | Chỉ gọi Float alarm khi mode Float có bằng chứng. |
| 8 | Charge overcurrent | `0,2C` | Dùng trị tuyệt đối dòng nạp sau chuẩn hóa dấu và capacity cấu hình. |
| 9 | Low SoC | `<70%` | Cấu hình được, lưu method/quality SoC. |
| 10 | High ambient temperature | `>40°C` | Alarm ambient riêng với alarm cell. |
| 11 | Midpoint voltage | Chênh `>2 V` | Cần tín hiệu midpoint và history. |
| 12 | Sensor/module failure | Mất kết nối | Nâng warning hiện có thành event có active/recovered/acknowledgement. |

Trong phạm vi task `implement-discharge-calibration`, phần phải sửa ngay là hợp đồng dấu, việc worker đọc cấu hình direction, provenance raw/domain và phân quyền mutation. Các tín hiệu, alarm, workflow recharge và Baseline Report đầy đủ còn lại là acceptance backlog riêng; không được ngầm tuyên bố task nhỏ này đã đáp ứng toàn bộ §8/§14.

## 4. Tín hiệu MaxiEMS hiện có và giới hạn suy luận

### 4.1 Bằng chứng mã nguồn/cấu hình hiện tại

| Tín hiệu/hành vi | Bằng chứng chính xác | Khả năng sử dụng |
|---|---|---|
| Dòng giàn và nhiệt độ môi trường | `maxiems/io.openems.edge.bms.huasu.tc/src/io/openems/edge/bms/huasu/tc/BmsHuasuTc.java:14-38,126-170`; đọc thanh ghi TC `0x0003` và `0x0004` tại `BmsHuasuTcImpl.java:100-111`. | Có dấu và nhiệt độ môi trường. Đơn vị dòng là `DEZIAMPERE`, tức bước biểu diễn 0,1 A. |
| Giải mã dấu TC | `BmsHuasuTcImpl.java:75-98`; bộ tính chỉ chia một lần từ deciampere sang ampere tại `ControllerBmsHuasuTcBulkCreatorImpl.java:196-209`. | Bảo toàn bit dấu của thiết bị, nhưng mã không chứng minh chiều vật lý đã đấu đúng. |
| Điện áp/nhiệt độ/nội trở từng cell | `maxiems/io.openems.edge.bms.huasu.ta/src/io/openems/edge/bms/huasu/ta/BmsHuasuTaImpl.java:102-114`. | Cho phép tính tổng, trung bình, cực trị và kiểm tra đầy đủ cell. |
| Snapshot nguyên tử | `BmsStringSnapshot.java:8-20,22-35`; điểm công bố duy nhất tại `ControllerBmsHuasuTcBulkCreatorImpl.java:421-458`. | Tránh đọc một thế hệ tính toán dở dang. Snapshot có thời điểm, tổng áp, dòng, ambient, SoC/SoH và cell. |
| Tổng áp/SoC | Tính và đưa vào snapshot tại `ControllerBmsHuasuTcBulkCreatorImpl.java:439-453`; SoC cell dùng điện áp và có thể dùng dòng/nhiệt tại `:285-306`. | Hữu ích làm bằng chứng phụ; SoC hiện tại không phải phép xác nhận “đã nạp đầy” theo quy trình §8. |
| Dữ liệu một phần | Khi TA thiếu/lỗi, bộ tính có thể sao chép giá trị cell từ snapshot trước và gắn cảnh báo tại `ControllerBmsHuasuTcBulkCreatorImpl.java:228-256`; timestamp chỉ tiến khi có ít nhất một TA mới tại `:325-345`. | Baseline không được nhận khi có bất kỳ cell thiếu/cảnh báo; phát hiện chế độ không nên nhầm giá trị cell được giữ lại là phép đo mới đồng thời. |
| Chặn readiness | `BmsStringReadinessDiagnostics.java:23-37,97-163,178-239`; hợp đồng tại `.trellis/spec/backend/bms-string-readiness.md:16-29`. | Sau tạo/cập nhật, phải chờ đúng thế hệ component và snapshot. `complete` không đồng nghĩa mọi TA đã đọc thành công; `completeReadAt` mới là mốc mọi TA/TC đã đọc. |
| Chặn stale/mismatch | `BmsStringDataReader.java:21-22,29-72,73-102`: timeout 60 giây, giấu dữ liệu khi readiness đang chờ hoặc số cell không khớp. | Có cổng tươi tối thiểu cho UI/API; quy trình baseline cần cổng nghiêm hơn là mọi cell hợp lệ và TC thành công. |
| Cấu hình điện áp | Mô hình có `cellQty`, dung lượng, `cutoffVoltage`, `floatVoltage`, `boostVoltage` tại `BmsStringModels.java:11-14`; lifecycle lưu metadata tại `BmsStringLifecycle.java:402-417`. | Có setpoint danh nghĩa từng cell; bộ tính hiện chỉ nhận cutoff/float, không nhận boost tại `BmsStringLifecycle.java:366-379`. |
| Cấu hình triển khai | `maxiems/config/BMS/Huasu/TC/43e2601a-9451-46b1-9bfe-9134a9ac45b9.config:6-17`: 110 cell, 200 Ah, cutoff 1,85 V, float 2,30 V, boost 2,45 V, `rNew=1450 µΩ`. Bộ tính tương ứng tại `maxiems/config/Controller/BmsHuasuTc/BulkCreator/185c980a-4bf6-4f76-ab4e-8f0166de6fa2.config:3-10`. | Tổng danh nghĩa suy ra là 253,0 V `Float` và 269,5 V `Boost` trước bù nhiệt; không được dùng 236/251 V. |
| API hiện hành | `BmsStringJsonApi.java:85-104` trả cấu hình, dòng, ambient, tổng áp, SoC/SoH, timestamp/tuổi/stale. | Không trả chế độ tủ nạp, charger output, DC bus/load current hay trạng thái contactor. |
| Mâu thuẫn chiều trong chức năng xả | Hướng dẫn quy ước xả dương, nạp âm; nhưng `DischargeCalibrationService.java:133-147` đặt `magnitude=-current` và coi `current>0` là nạp. Cấu hình `direction` được lưu tại `DischargeJsonApi.java:39-41`, nhưng đoạn xử lý trên không đọc nó. | Không thể dùng giả định chiều của dịch vụ xả làm chuẩn cho state model trước khi kiểm chứng dây/firmware và thống nhất ánh xạ. |

### 4.2 Điều hiện tại có thể phát hiện

Sau khi xác minh và cấu hình đúng chiều dòng, dữ liệu tươi có thể cho bằng chứng khá mạnh về **xả** nếu dòng vượt deadband theo chiều xả trong một khoảng duy trì. Có thể nhận biết điện áp đang gần dải `Float` hay `Boost` đã bù nhiệt nếu đã khai báo hệ số và nhiệt độ tham chiếu. Có thể loại bỏ kết quả khi snapshot stale, readiness chưa xong, cấu hình lệch số cell hoặc TC/TA lỗi.

### 4.3 Điều hiện tại không thể kết luận có thẩm quyền

1. **Không thể phân biệt tin cậy `Float` và `Boost` chỉ bằng độ lớn dòng.** Hai chế độ có vùng dòng chồng nhau trong giai đoạn chuyển tiếp/cuối nạp; `Float` bất thường cũng có thể có dòng cao.
2. Điện áp giàn gần setpoint chỉ là bằng chứng suy diễn: điện áp đầu cực chịu ảnh hưởng tải, sụt áp dây, diode, tủ nạp song song và nhiệt độ; tài liệu còn ghi `251 V` dùng “khi tách tải”.
3. Không thể khẳng định “đã nạp đầy” chỉ từ SoC hiện hành hoặc điện áp.
4. Không thể thu baseline `<100 mA` đáng tin từ TC hiện tại: một bước `0,1 A` bằng chính 100 mA; giá trị hiển thị `0,0 A` không tự chứng minh dòng thực `<100 mA` nếu chưa biết quy tắc lượng tử hóa/sai số và hiệu chuẩn.
5. Không tìm thấy trong luồng BMS hiện tại channel chuyên biệt cho `Float/Boost`, điện áp/dòng đầu ra tủ nạp, điện áp thanh cái độc lập, dòng tải DC hoặc phản hồi contactor/load-bank. Các component không liên quan ở bundle ESS/EVCS không phải tín hiệu của giàn BMS này.

## 5. Mô hình trạng thái đề xuất làm đầu vào thiết kế

Đây là mô hình **đề xuất kỹ thuật**, không phải thuật toán được tài liệu hướng dẫn quy định. Mọi giá trị thời gian, deadband, dải sai số và hysteresis dưới đây phải là tham số cấu hình được kỹ sư phê duyệt theo tủ nạp, cảm biến và nhà sản xuất.

### 5.1 Thứ tự ưu tiên bằng chứng

1. **Phản hồi vật lý tươi của tủ nạp**: `chargerMode=FLOAT/BOOST`, trạng thái chạy/lỗi, điện áp và dòng output. Đây là nguồn có thẩm quyền cao nhất cho chế độ tủ nạp.
2. **Phản hồi contactor/MCB/load-bank/DC bus**: xác nhận topology thực tế và phân biệt xả thử, tải đang nối, tủ nạp bị cô lập.
3. **Xác nhận thủ công có thời hạn** của người được phân quyền, kèm mã công việc/lý do/thời điểm; không được tồn tại vô thời hạn và không được thắng phản hồi vật lý mâu thuẫn.
4. **Suy diễn từ TC/TA**: chiều dòng, dải điện áp đã bù nhiệt, SoC và ổn định. Kết quả phải mang nhãn `HEURISTIC`, không thay cho feedback tủ nạp.

### 5.2 Cổng chất lượng chung

Trước mọi phân loại phải thỏa: API `active=true`; không `snapshotStale`; `snapshotAgeMs < freshnessTimeout`; số cell snapshot bằng cấu hình; không còn `READINESS_PENDING`/`CONFIGURATION_MISMATCH`; dòng, ambient và tổng áp khác `null`. Sau một thay đổi cấu hình, yêu cầu readiness `complete=true`; để thu baseline còn phải có `completeReadAt` và mọi `unavailableTaCellIds` rỗng, mọi cell không có `availabilityWarning`.

Nếu bất kỳ điều bắt buộc nào sai, vào `DU_LIEU_KHONG_HOP_LE`; không giữ trạng thái nạp cũ như thể vẫn còn đúng. Khi dữ liệu phục hồi, chờ một cửa sổ ổn định mới rồi mới thoát trạng thái này.

### 5.3 Chuẩn hóa dấu

- **Hợp đồng mặc định bắt buộc của miền nghiệp vụ theo §3**:
  `I_charge < 0`, `I_discharge > 0`. Quy ước này áp dụng thống nhất cho state
  machine, API, PostgreSQL, alarm, báo cáo và giao thức xuất dữ liệu.
- Lưu riêng `rawCurrent`, `polarityMapping`, `domainCurrent` và phiên bản hiệu chuẩn.
  `rawCurrent` giữ nguyên dấu từ thiết bị; `domainCurrent` luôn tuân theo hợp đồng
  mặc định nêu trên.
- `polarityMapping` mặc định là `AS_IS`, với giả định cảm biến/firmware tuân theo
  tài liệu. Khi commissioning, phải dùng một thao tác nạp/xả vật lý đã biết để
  kiểm chứng. Nếu phần cứng trả dấu ngược thì cấu hình `INVERTED` tại adapter;
  không đổi quy ước của miền nghiệp vụ.
- Nếu mapping chưa được kiểm chứng hoặc tín hiệu thực tế mâu thuẫn với mode tủ
  nạp, trạng thái phụ thuộc chiều dòng phải là `KHONG_XAC_DINH` hoặc
  `DU_LIEU_KHONG_HOP_LE`; không tự học và không tự đảo dấu.
- Dùng deadband quanh 0 lớn hơn sai số/độ phân giải cảm biến. **Ví dụ đề xuất**, không phải giá trị trong hướng dẫn: `I_zero_enter=0,2 A`, `I_zero_exit=0,3 A` với TC 0,1 A; giá trị thực phải dựa trên thử nghiệm nhiễu và datasheet.

### 5.4 Mục tiêu điện áp có bù nhiệt

Với `N` cell và nhiệt độ tham chiếu `T` đã được kỹ sư chọn:

```text
Vfloat_cell(T) = Vfloat_25 + Kfloat × (T - 25)
Vboost_cell(T) = Vboost_25 + Kboost × (T - 25)
Vfloat_string(T) = N × Vfloat_cell(T)
Vboost_string(T) = N × Vboost_cell(T)
```

`Vfloat_25`, `Vboost_25`, `Kfloat`, `Kboost`, nguồn nhiệt độ dùng bù, giới hạn nhiệt độ áp dụng và phiên bản setpoint phải là cấu hình có nguồn gốc nhà sản xuất. Hướng dẫn chỉ cho giá trị tham khảo khoảng `-3 mV/°C` và `-5 mV/°C`; cấu hình repository hiện không lưu hệ số hay nhiệt độ tham chiếu.

Tạo hai dải không chồng nhau quanh mục tiêu. **Ví dụ đề xuất**: dải vào `±0,02 V/cell`, dải thoát `±0,03 V/cell`; nếu hai dải chồng nhau hoặc điện áp nằm giữa hai dải thì không suy diễn `Float/Boost`. Dải tổng phải tính bằng `N × dải mỗi cell`, không dùng số tổng cố định.

### 5.5 Trạng thái, bằng chứng vào/ra

| Trạng thái | Bằng chứng vào | Bằng chứng ra/chuyển |
|---|---|---|
| `DU_LIEU_KHONG_HOP_LE` | Cổng freshness/readiness/shape/channels không đạt, chiều chưa hợp lệ trong phép phân loại cần chiều, hoặc feedback vật lý mâu thuẫn. | Dữ liệu đạt liên tục qua cửa sổ hồi phục đề xuất, ví dụ 3 snapshot; sau đó đánh giá lại, không tự quay về trạng thái cũ. |
| `KHONG_XAC_DINH` | Dữ liệu hợp lệ nhưng không đủ bằng chứng: dòng trong deadband, điện áp ngoài/giữa dải, chưa có feedback chế độ, hoặc các nguồn không đồng thuận nhưng chưa phải lỗi dữ liệu. | Khi một trạng thái khác đạt đủ dwell và nguồn ưu tiên không phủ định. |
| `SAN_SANG` | Xác nhận quy trình đã đưa giàn về phục vụ; không xả; không `Boost`; SoC/điện áp trong phạm vi vận hành đã phê duyệt. Đây là trạng thái khả dụng, không đồng nghĩa `Float` nếu thiếu mode feedback. | Có xả, nạp xác định, mất chất lượng hoặc người vận hành rút giàn khỏi phục vụ. |
| `XA` | Chiều đã xác nhận; `domainCurrent > I_discharge_enter` trong dwell; hoặc load-bank/contactor xác nhận xả. | Chỉ thoát khi `< I_discharge_exit` trong dwell thoát; dùng hysteresis `I_discharge_exit < I_discharge_enter`. Phản hồi load-bank đang đóng được ưu tiên. |
| `NAP_TANG_CUONG` | Tốt nhất: feedback tủ nạp `BOOST`. Nếu chỉ suy diễn: dòng theo chiều nạp **và** điện áp nằm trong dải `Boost(T)` đủ dwell, không có feedback phủ định; phải gắn `HEURISTIC`. | Feedback chuyển `FLOAT/OFF/FAULT`, có xả, điện áp rời dải thoát đủ dwell hoặc dữ liệu lỗi. Dòng giảm nhỏ không tự kết thúc `Boost`. |
| `NAP_BU_CHUA_ON_DINH` | Feedback `FLOAT`, hoặc suy diễn từ chiều nạp/điện áp gần `Float(T)`, nhưng chưa đủ thời gian ổn định; cũng là trạng thái chuyển tiếp ngay sau `Boost`. | Sang `NAP_BU_ON_DINH` khi đạt cửa sổ ổn định; sang trạng thái khác khi feedback/dòng/điện áp đổi hoặc dữ liệu lỗi. |
| `NAP_BU_ON_DINH` | `FLOAT` được xác nhận; điện áp trong dải; không xả; dòng, điện áp và nhiệt độ ổn định trong dwell. **Ví dụ đề xuất**: ít nhất 30 phút, mẫu tối đa 5 phút, độ lệch chuẩn/độ dốc nằm trong giới hạn cấu hình. | Thoát ngay về `NAP_BU_CHUA_ON_DINH` khi vượt dải vào nhưng chưa vượt dải thoát; thoát sang trạng thái tương ứng khi vượt dải thoát đủ dwell, feedback đổi, hoặc có xả. |

Không nên dùng `SAN_SANG` làm cha thay thế các trạng thái điện; có thể triển khai nó như một trục `serviceReadiness` riêng với trục `electricalMode`. Nếu chỉ được phép có một enum, thứ tự ưu tiên an toàn là `DU_LIEU_KHONG_HOP_LE` → `XA` → mode tủ nạp có feedback → trạng thái suy diễn → `SAN_SANG/KHONG_XAC_DINH`.

### 5.6 Cửa sổ ổn định và hysteresis

Hướng dẫn quy định ghi dòng mỗi 5 phút trong §14 nhưng **không quy định** dwell, độ dốc, độ lệch chuẩn, deadband hoặc hysteresis. Các giá trị sau chỉ là điểm khởi đầu đề xuất để hiệu chỉnh tại site:

- Chu kỳ đánh giá tối đa 5 phút; giữ snapshot gốc nhanh hơn nếu có.
- **Quyết định sản phẩm:** thời gian vào mode không hardcode; cấu hình theo giây
  bằng `modeEntryDelaySeconds`. Dấu dòng phải duy trì liên tục trong toàn bộ thời
  gian này. Nếu dòng vào deadband, đổi dấu, stale hoặc mất quality trước khi hết
  thời gian thì reset bộ đếm về 0.
- Có thể cấu hình riêng theo mode khi cần bằng
  `chargeEntryDelaySeconds`, `dischargeEntryDelaySeconds`,
  `floatEntryDelaySeconds` và `boostEntryDelaySeconds`; nếu không khai báo thì
  dùng `modeEntryDelaySeconds` chung.
- Thời gian thoát mode dùng `modeExitDelaySeconds` để tránh dao động trạng thái;
  lỗi dữ liệu hoặc alarm an toàn nghiêm trọng được phép thoát ngay.
- Cửa sổ ổn định để thu baseline là tham số riêng
  `baselineStabilityDurationSeconds`, không dùng chung với thời gian vào mode.
- Hysteresis điện áp: dải thoát rộng hơn dải vào; hysteresis dòng: ngưỡng thoát thấp hơn ngưỡng vào.
- Mọi thay đổi cấu hình, hiệu chuẩn, số cell hoặc polarity làm mất cửa sổ đang tích lũy.

Ví dụ logic xác nhận chiều dòng:

```text
domainCurrent < -chargeDeadband liên tục đủ chargeEntryDelaySeconds
    -> CHARGING

domainCurrent > dischargeDeadband liên tục đủ dischargeEntryDelaySeconds
    -> DISCHARGING

dòng vào deadband hoặc đổi dấu trước thời hạn
    -> reset pending transition
```

Các thời gian mặc định phải được chốt trong cấu hình sản phẩm/site; tài liệu VRLA
không cung cấp giá trị mặc định cho chúng.

## 6. Tín hiệu vật lý bổ sung tối thiểu để phát hiện có thẩm quyền

1. **Mode/status của tủ nạp**: ít nhất `FLOAT`, `BOOST/EQUALIZE`, `OFF`, `FAULT`, kèm timestamp/quality và nguồn tủ nạp nếu có hai tủ.
2. **Điện áp và dòng output của tủ nạp**, đo độc lập với TC của giàn; phép đo dòng cần đủ độ phân giải/sai số để quyết định `<100 mA` nếu dùng cho baseline.
3. **Điện áp DC bus** hoặc kênh đồng hồ tủ DC độc lập để thực hiện đúng bước đối chiếu §9.
4. **Dòng tải DC** để tách dòng tủ nạp, dòng giàn và dòng tải khi chúng cùng nối bus; nếu topology không cho phép suy ra bằng ba dòng thì cần đo tại từng nhánh thích hợp.
5. **Phản hồi contactor/MCB/load-bank** theo topology: xác nhận tải chuẩn đang nối, tủ nạp đang cô lập/nối, diode giảm áp hoặc bus coupler nếu ảnh hưởng setpoint.

Ba nhóm đầu tiên — mode/status, charger output V/I, DC bus/load current — là tối thiểu để phân biệt mode và kiểm chứng vật lý. Phản hồi contactor/load-bank là bắt buộc thêm cho quy trình baseline/xả tự động hoặc khi topology khiến các dòng không thể tách được.

## 7. Quy trình thu và đề bạt baseline dòng nạp bù

### 7.1 Điều kiện đủ để mở một lần thu

1. Asset xác nhận ắc quy **mới** hoặc thuộc đợt commissioning được phê duyệt; nếu lưu kho trên một năm phải theo nạp lần đầu §8.
2. Có hồ sơ hoàn thành nạp 12–14 giờ, xả xác định dung lượng đến giới hạn được duyệt, nạp tăng cường lại 4–8 giờ và chuyển sang phụ nạp đến đầy.
3. `FLOAT` được xác nhận bằng feedback tủ nạp hoặc xác nhận thủ công có thời hạn; không dùng current magnitude làm chứng cứ mode duy nhất.
4. Mục tiêu điện áp đã bù nhiệt, số cell, model, dung lượng, polarity và dụng cụ đo đã được xác nhận.
5. Cổng baseline nghiêm ngặt đạt: snapshot tươi, readiness hoàn tất, `completeReadAt` có giá trị sau thao tác, đủ 110/`N` cell, không warning, không alarm nhiệt/áp/cảm biến.

### 7.2 Thu bằng chứng

Lưu một gói ứng viên bất biến gồm:

- ID giàn/cell, số serial/lô nếu có, `N`, model, dung lượng, phiên bản cấu hình.
- Thời điểm bắt đầu/kết thúc, timezone, người thao tác, người giám sát, work order và lý do.
- Mode/status tủ nạp, output V/I, bus voltage, load current, trạng thái MCB/contactor/load-bank.
- Chuỗi mẫu có timestamp/quality: dòng giàn độ phân giải cao, ambient, tổng áp, từng cell V/T/IR, SoC và cảnh báo; khuyến nghị giữ cả giá trị thô và đã quy đổi.
- Midpoint, ripple khi chưa nối tải và khi nối tải như §8; model/serial/chứng chỉ hiệu chuẩn của dụng cụ ngoài.
- Công thức bù nhiệt, nhiệt độ nguồn, setpoint tại 25 °C, setpoint đã bù, polarity mapping và sai số đo.
- Kết quả xả ban đầu Ah, cutoff, thời gian/dòng và liên kết báo cáo lần đầu theo §14.

### 7.3 Xác thực và điều kiện loại

Chỉ cho phép ứng viên đạt khi toàn bộ cửa sổ ở `NAP_BU_ON_DINH`, dòng miền nằm
trong khoảng nghiêm ngặt `-0,100 A < domainCurrent < 0 A`, đo bằng kênh có độ
phân giải/sai số được phê duyệt. Phải loại nếu:

- TC 0,1 A là bằng chứng dòng duy nhất; giá trị 0,0 A không đủ chứng minh `<100 mA`.
- Giá trị bằng hoặc lớn hơn 100 mA, sai dấu, polarity chưa xác minh, mode là `Boost/XA/KHONG_XAC_DINH`.
- Dữ liệu stale, readiness chưa xong, thiếu cell, warning, timestamp không đồng bộ hoặc cấu hình đổi giữa cửa sổ.
- Điện áp không nằm trong dải `Float(T)`, dòng/áp/nhiệt chưa ổn định, có switching tải hoặc feedback tủ nạp mâu thuẫn.
- Có cảnh báo nhiệt độ, quá dòng, lỗi cảm biến, charger fault, hoặc chưa hoàn thành chu trình §8.
- Thiếu người có thẩm quyền, thiếu chứng chỉ dụng cụ, hoặc bằng chứng bị sửa/không truy nguyên được.

### 7.4 Phê duyệt, lưu giữ và sử dụng về sau

- Tách `baseline candidate` khỏi `active baseline`. Người thao tác tạo ứng viên; người có vai trò phê duyệt khác đề bạt, ghi actor, thời gian, lý do và chữ ký/xác nhận điện tử.
- Bản được đề bạt phải bất biến, có hash hoặc cơ chế phát hiện sửa đổi, liên kết dữ liệu thô và phiên bản cấu hình/ngưỡng.
- Khi có baseline mới, baseline cũ không bị ghi đè: đánh dấu `superseded`, giữ hiệu lực từ/đến và lý do thay thế. Không tự đề bạt từ dữ liệu định kỳ.
- Cảnh báo vận hành về sau so `I_float` với: baseline đã duyệt, mức tỷ lệ `50 mA/100 Ah`, mốc tháng `<200 mA`, mốc `>300 mA`, và quy tắc biến thiên sau khi câu 30% được làm rõ. Mỗi phép so phải ghi rõ nguồn ngưỡng; không trộn thành một threshold duy nhất.
- Một giá trị vận hành bất thường chỉ sinh cảnh báo/case điều tra; **không tự động cập nhật baseline**. Thay baseline cần một quy trình commissioning/re-baseline riêng và phê duyệt.

## 8. Ví dụ 106 cell và cách áp dụng cho triển khai 110 cell

### 8.1 Ví dụ nguyên văn của hướng dẫn

Bảng 5 §5.4, trang 11/25 đưa ở 30 °C:

- `Vfloat_cell = 2,225 V`; bảng ghi tổng 106 cell là `236 V`.
- `Vboost_cell = 2,375 V`; bảng và đoạn sau ghi tổng là `251 V`, dùng khi tách tải.

Phép nhân số học trực tiếp cho `2,225 × 106 = 235,85 V`, phù hợp khi làm tròn thành 236 V. Riêng `2,375 × 106 = 251,75 V`, trong khi tài liệu ghi 251 V; báo cáo phải giữ nguyên số tài liệu và đồng thời ghi rõ sai khác số học này, không âm thầm biến nó thành setpoint phổ quát.

Ở 25 °C, Bảng 5 dùng `2,24 V/cell` và `2,40 V/cell`, tương ứng ghi `237,5 V` và `254,4 V` cho 106 cell. Các số 236/251 V thuộc ví dụ 106 cell, 30 °C và topology nêu trong hướng dẫn.

### 8.2 Triển khai hiện tại 110 cell

Cấu hình hiện tại là `N=110`, `Vfloat=2,30 V/cell`, `Vboost=2,45 V/cell`, nên tổng danh nghĩa trước bù nhiệt là:

```text
Vfloat_string = 110 × 2,30 = 253,0 V
Vboost_string = 110 × 2,45 = 269,5 V
```

Không được hardcode 236/251 V. Nếu 2,30/2,45 là setpoint ở 25 °C và kỹ sư phê duyệt dùng hệ số tham khảo `-3/-5 mV/°C`, thì ví dụ tính ở 30 °C sẽ là `251,35 V Float` và `266,75 V Boost`; đây chỉ là **ví dụ suy ra**, vì repository hiện không ghi nhiệt độ tham chiếu/hệ số và dải Vision trong Bảng 4 còn cho `-3,3 mV/°C` ở `Float`. Giá trị vận hành thật phải lấy từ model ắc quy/tủ nạp và cấu hình được duyệt.

## 9. Các câu hỏi chưa được giải quyết

1. Firmware và đấu dây TC tại site thực tế có tuân theo dấu mặc định hay adapter
   phải dùng `polarityMapping=INVERTED`? Mọi API vẫn bắt buộc tuân quy ước §3 và
   lưu cả raw/domain.
2. Sai số, độ phân giải thực, quy tắc làm tròn và chứng chỉ hiệu chuẩn của TC là gì? Có kênh dòng mA riêng để thu baseline không?
3. Tủ nạp cung cấp giao thức/channel nào cho `FLOAT/BOOST/OFF/FAULT`, output V/I và tủ nào đang cấp bus?
4. Topology đo dòng hiện tại: TC nằm trên nhánh giàn hay bus; có hai tủ/giàn song song, diode giảm áp hoặc bus coupler nào ảnh hưởng phép suy dòng?
5. `floatVoltage`/`boostVoltage` hiện tại là giá trị tại 25 °C, giá trị đã bù tại site hay chỉ metadata? Hệ số và nguồn nhiệt độ chuẩn là gì?
6. “Đến khi đầy” trong §8/§11 được tủ nạp xác định bằng thuật toán/điều kiện nào; có cờ `charge complete` không?
7. Câu kiểm tra tháng “không quá 30% dòng ... lần đo trước” nghĩa là không tăng quá 30% hay không vượt 30% giá trị trước?
8. Mốc 300 mA là cố định cho ví dụ 200 Ah hay phải scale theo `50 mA/100 Ah` cho dung lượng khác?
9. Ai có quyền tạo, kiểm tra và đề bạt baseline; có yêu cầu hai người phê duyệt và thời hạn tái xác lập không?
10. Dùng nhiệt độ ambient, trung bình cell hay cảm biến cực âm nào cho bù nhiệt của tủ nạp và báo cáo baseline?

## 10. Khuyến nghị triển khai theo giai đoạn

### Giai đoạn 0 — MVP tin cậy với tín hiệu hiện có

- Áp dụng cổng freshness/readiness/shape; xuất `DU_LIEU_KHONG_HOP_LE` hoặc `KHONG_XAC_DINH` thay vì đoán `Float/Boost`.
- Áp dụng mặc định `I_charge < 0`, `I_discharge > 0`; xác minh mapping tại site,
  sau đó phát hiện `XA` bằng `domainCurrent > 0` có hysteresis/dwell.
- Hiển thị điện áp gần dải cấu hình như **bằng chứng tham khảo**, không gọi là mode có thẩm quyền.
- Thu baseline bằng quy trình thủ công có kiểm soát và đồng hồ dòng đủ độ phân giải; MaxiEMS lưu bằng chứng/approval nhưng không dùng TC 0,1 A để tự xác nhận `<100 mA`.
- Chỉ đánh giá cảnh báo `>300 mA` như cảnh báo `Float` khi mode `Float` đã được người vận hành xác nhận có thời hạn; nếu không, ghi “dòng nạp cao/chưa rõ mode”.

### Giai đoạn 1 — Phát hiện mode có phản hồi vật lý

- Tích hợp mode/status và output V/I của tủ nạp, bus/load current và feedback MCB/contactor cần thiết.
- Lưu hệ số bù nhiệt, nhiệt độ tham chiếu, dải vào/ra, dwell, hysteresis và nguồn phê duyệt.
- Triển khai state model có provenance (`AUTHORITATIVE`, `MANUAL_CONFIRMED`, `HEURISTIC`) và lịch sử chuyển trạng thái.

### Giai đoạn 2 — Baseline và cảnh báo có audit

- Tạo hồ sơ ứng viên bất biến, kiểm tra tự động điều kiện loại, phân quyền đề bạt/supersede và audit actor/thời gian/lý do.
- Đánh giá đồng thời baseline-relative, capacity-normalized, ngưỡng tháng và ngưỡng 300 mA; không tự ghi đè baseline.
- Liên kết baseline với báo cáo nạp/xả lần đầu, dữ liệu từng cell, midpoint, ripple, charger output và chứng chỉ dụng cụ.

### Hành vi chỉ mang tính heuristic nếu chưa bổ sung tín hiệu

`NAP_TANG_CUONG`, `NAP_BU_CHUA_ON_DINH` và `NAP_BU_ON_DINH` suy từ dòng + điện áp + ambient chỉ là ước đoán. Chúng có thể phục vụ hiển thị/trend sau khi gắn nhãn rõ, nhưng không nên là cơ sở duy nhất cho baseline, điều khiển MCB/tủ nạp, xác nhận đã đầy hoặc kết luận an toàn.

## 11. Checklist chức năng và kế hoạch triển khai đầy đủ

Đây là checklist chuẩn để theo dõi thực hiện. Sau mỗi thay đổi liên quan, phải cập
nhật cột **Trạng thái**, **Bằng chứng triển khai** và các phần giải thích tương ứng
trong chính tài liệu này.

Quy ước trạng thái:

```text
CHUA_LAM       Chưa bắt đầu
DANG_LAM       Đang triển khai, chưa đạt acceptance criteria
CHO_XAC_NHAN   Đã viết nhưng còn chờ quyết định hoặc phần cứng
DA_KIEM_TRA    Code và test đã qua quality check
DA_TRIEN_KHAI  Đã xác minh trên thiết bị/site mục tiêu
```

| ID | Chức năng phải triển khai | Thiết kế/kết quả yêu cầu | Vị trí dự kiến | Trạng thái | Bằng chứng triển khai |
|---|---|---|---|---|---|
| CUR-01 | Mô hình cảm biến dòng | Lưu sensor ID, model, serial, resolution, accuracy, calibration, quality và timestamp. | BMS Core + Platform PostgreSQL | `CHUA_LAM` | Chưa có |
| CUR-02 | Giá trị raw và domain | Lưu `rawCurrent`, `domainCurrent`, `polarityMapping`, phiên bản mapping; không làm mất giá trị raw. | BMS Core calculator/snapshot | `CHUA_LAM` | Chưa có |
| CUR-03 | Quy ước dấu mặc định | Bắt buộc `Icharged < 0`, `Idischarged > 0` trong API, database, alarm, report và protocol output. | BMS Core/API/Platform/Modbus | `CHUA_LAM` | Quyết định đã chốt, code chưa đồng bộ |
| CUR-04 | Mapping phần cứng | Mặc định `AS_IS`; cho phép admin chọn `INVERTED` sau commissioning, có audit; không tự học/đảo dấu. | BMS Core configuration + UI | `CHUA_LAM` | Chưa có |
| CUR-05 | Cổng chất lượng dòng | Loại stale, invalid, out-of-range, calibration hết hạn và timestamp không đồng bộ. | Calculator + lifecycle service | `CHUA_LAM` | Chưa có |
| MOD-01 | State machine mode | Triển khai `DU_LIEU_KHONG_HOP_LE`, `KHONG_XAC_DINH`, `SAN_SANG`, `XA`, `NAP_TANG_CUONG`, `NAP_BU_CHUA_ON_DINH`, `NAP_BU_ON_DINH`. | BMS Core service | `CHUA_LAM` | Chưa có |
| MOD-02 | Thời gian vào mode | Cấu hình `modeEntryDelaySeconds` và override theo mode; đúng dấu liên tục đủ thời gian mới chuyển. | BMS Core config + UI | `CHUA_LAM` | Quyết định đã chốt, code chưa có |
| MOD-03 | Thời gian thoát mode | Cấu hình `modeExitDelaySeconds`; lỗi chất lượng/alarm an toàn được thoát ngay. | BMS Core config + UI | `CHUA_LAM` | Chưa có |
| MOD-04 | Deadband và hysteresis | Cấu hình deadband quanh 0, ngưỡng vào/ra nạp-xả và reset pending transition khi đổi dấu/stale. | BMS Core service | `CHUA_LAM` | Chưa có |
| MOD-05 | Bù nhiệt điện áp | Lưu `Vfloat/Vboost` tại nhiệt độ tham chiếu, hệ số, nguồn nhiệt độ; tính mục tiêu theo số cell. | String model + lifecycle + mode service | `CHUA_LAM` | Chưa có |
| MOD-06 | Nguồn xác định mode | Lưu provenance `AUTHORITATIVE`, `MANUAL_CONFIRMED`, `HEURISTIC`; ưu tiên feedback tủ nạp. | BMS Core + Platform | `CHO_XAC_NHAN` | Chờ xác nhận tín hiệu tủ nạp |
| MOD-07 | Lịch sử chuyển mode | Lưu mode trước/sau, thời điểm, bằng chứng, quality, cấu hình và lý do. | Platform PostgreSQL | `CHUA_LAM` | Chưa có |
| BAS-01 | Workflow baseline | Triển khai `DRAFT`, `PREREQUISITES_PENDING`, `CAPTURING`, `CANDIDATE`, `REJECTED`, `APPROVED`, `SUPERSEDED`. | Platform lifecycle service | `CHUA_LAM` | Chưa có |
| BAS-02 | Checklist điều kiện mở capture | Kiểm tra quy trình nạp/xả/nạp lại, Float, readiness, `completeReadAt`, đủ cell, không warning/alarm và calibration hợp lệ. | Platform service + BMS Core reader | `CHUA_LAM` | Chưa có |
| BAS-03 | Cửa sổ ổn định baseline | Cấu hình `baselineStabilityDurationSeconds`; toàn cửa sổ phải ở `NAP_BU_ON_DINH`. | Platform service | `CHUA_LAM` | Chưa có |
| BAS-04 | Điều kiện dòng baseline | Chỉ chấp nhận `-0,100 A < domainCurrent < 0 A` bằng cảm biến đủ resolution/accuracy. | Platform service | `CHUA_LAM` | Quyết định đã chốt, code chưa có |
| BAS-05 | Evidence package bất biến | Lưu raw/domain current, mode, charger output, điện áp, ambient, từng cell, SoC/SoH, quality, config, actor và work order. | Platform PostgreSQL | `CHUA_LAM` | Chưa có |
| BAS-06 | Approval và versioning | Tách candidate/active baseline, phê duyệt có role, baseline mới supersede nhưng không ghi đè/xóa baseline cũ. | Platform API + PostgreSQL | `CHUA_LAM` | Chưa có |
| BAS-07 | Rejection reasons | Trả và lưu lý do cụ thể: sai mode/dấu/ngưỡng, stale, thiếu cell, alarm, config đổi hoặc thiếu quyền. | Platform service/API/UI | `CHUA_LAM` | Chưa có |
| ALM-01 | Alarm dòng Float | Đánh giá riêng baseline-relative, `50 mA/100 Ah`, `<200 mA`, `>300 mA`; không gộp thành một threshold. | Platform alarm service | `CHUA_LAM` | Chưa có |
| ALM-02 | Alarm mode và sensor | Thêm polarity conflict, charger-mode conflict, sensor stale/fault, calibration hết hạn, Float mất ổn định. | Platform alarm service | `CHUA_LAM` | Chưa có |
| ALM-03 | Alarm state/history | Có first/last occurrence, active/recovered, acknowledgement, delay, hysteresis, repeat và actor. | Platform PostgreSQL/API | `CHUA_LAM` | Email hiện có chưa đủ contract này |
| API-01 | API đọc mode/baseline | Cung cấp mode hiện tại/lịch sử, current history, active baseline, candidate và baseline history. | BMS API/Platform API | `CHUA_LAM` | Chưa có |
| API-02 | API thao tác baseline | Start, stop, reject, approve, supersede; validation server-side và role bắt buộc. | Platform API | `CHUA_LAM` | Chưa có |
| API-03 | API calibration/polarity | Calibrate sensor, confirm polarity/mode; lưu audit và không cho viewer sửa. | Platform API | `CHUA_LAM` | Chưa có |
| UI-01 | Hiển thị mode | Hiển thị mode, provenance, raw/domain current, quality và pending entry timer. | Svelte UI | `CHUA_LAM` | Chưa có |
| UI-02 | Baseline wizard | Checklist điều kiện, capture progress, reject reasons, candidate review và approval. | Svelte UI | `CHUA_LAM` | Chưa có |
| UI-03 | Trend và lịch sử | Hiển thị dòng so baseline, mode transition, alarm và các phiên bản baseline. | Svelte UI | `CHUA_LAM` | Chưa có historian tương ứng |
| RPT-01 | Báo cáo baseline | Xuất báo cáo có raw evidence, unit, quality, timestamp, method, config version và approval. | Platform report API + UI | `CHUA_LAM` | Chưa có |
| RPT-02 | Báo cáo vận hành | Báo cáo mode, dòng Float tháng, alarm, calibration và re-baseline comparison. | Platform report API + UI | `CHUA_LAM` | Chưa có |
| SEC-01 | Phân quyền | Viewer chỉ đọc; operator capture; supervisor reject; admin approve/supersede/calibrate/polarity. | Platform auth/API | `CHUA_LAM` | Chưa có role contract cho workflow này |
| SEC-02 | Audit bất biến | Ghi actor, time, reason, before/after, work order và config version cho mọi mutation. | Platform PostgreSQL | `CHUA_LAM` | Chưa có |
| TST-01 | Unit test state machine | Test dấu nạp/xả, deadband, dwell cấu hình, reset timer, hysteresis, stale và conflicting evidence. | BMS Core tests | `CHUA_LAM` | Chưa có |
| TST-02 | Test baseline | Test `<100 mA`, đúng mode, complete data, rejection, approval, supersede và immutable evidence. | Platform tests | `CHUA_LAM` | Chưa có |
| TST-03 | Test API/UI/data flow | Test role, serialization, persistence, restart recovery và end-to-end display. | API/Platform/UI | `CHUA_LAM` | Chưa có |
| DEP-01 | Migration và rollback | Migration idempotent, bảo toàn dữ liệu, rollback bằng disable service/API mà không ảnh hưởng TA/TC polling. | Platform migration + deployment | `CHUA_LAM` | Chưa có |
| HW-01 | Xác minh site | Xác minh polarity, accuracy, feedback tủ nạp, topology, timing mặc định và baseline trên thiết bị thật. | Commissioning/runbook | `CHUA_LAM` | Chưa thực hiện |

### Trình tự thực hiện chuẩn

1. `CUR-01` đến `CUR-05`: tạo nguồn dòng tin cậy và thống nhất dấu.
2. `MOD-01` đến `MOD-07`: phát hiện/lưu mode với timing cấu hình.
3. `BAS-01` đến `BAS-07`: thu, kiểm tra, phê duyệt và version baseline.
4. `ALM-01` đến `ALM-03`: alarm và lịch sử dựa trên mode/baseline.
5. `API-*`, `UI-*`, `RPT-*`: cung cấp thao tác, hiển thị và báo cáo.
6. `SEC-*`, `TST-*`, `DEP-01`: quality gate, bảo mật, migration và rollback.
7. `HW-01`: target validation trước khi đánh dấu `DA_TRIEN_KHAI`.

### Acceptance gate chung

Một chức năng chỉ được chuyển sang `DA_KIEM_TRA` khi:

- Code, cấu hình, API/database migration và UI liên quan đã đồng bộ.
- Có test cho good/base/bad cases và test module đã pass.
- Không phát sinh TA/TC Modbus read ngoài calculator/scheduled owner hiện tại.
- Dữ liệu stale/partial/readiness được xử lý đúng contract.
- Tài liệu này đã cập nhật trạng thái, bằng chứng file:line và quyết định mới.

Chỉ chuyển sang `DA_TRIEN_KHAI` sau khi có bằng chứng kiểm thử site/thiết bị mục
tiêu và ghi kết quả tại `HW-01`.

## 12. Tài liệu/spec liên quan

- `.trellis/tasks/08-05-string-readiness-diagnostics/research/vrla-lifecycle-guide-gap-analysis.md:72-79,87-99,148-178,193-200,295-315` — kiểm kê đầy đủ tài liệu, các ngưỡng dòng, khoảng trống mode/baseline và câu hỏi còn mở.
- `.trellis/spec/backend/bms-string-readiness.md:16-29` — hợp đồng readiness, fresh read và snapshot sau cấu hình.
- `.trellis/spec/backend/quality-guidelines.md:19-142` — snapshot nguyên tử, dữ liệu một phần và stale 60 giây.

## 13. Giới hạn xác minh

- Đã đọc toàn bộ extraction của DOCX và bản PDF 25 trang, kể cả các bảng/đoạn liên quan; số trang ở báo cáo này là số trang kết xuất đã quan sát, không lấy theo suy đoán.
- Chưa có quyền quan sát runtime phần cứng, dữ liệu PostgreSQL thực tế, sơ đồ đấu dây as-built, datasheet TC/tủ nạp, cấu hình PLC/SCADA hoặc chứng chỉ hiệu chuẩn; vì vậy polarity vật lý và khả năng có feedback ngoài repository vẫn chưa được xác minh.
- Các con số dwell, deadband, dải điện áp và hysteresis trong §5 được ghi rõ là tham số kỹ thuật đề xuất, không phải yêu cầu nguyên văn của hướng dẫn.
