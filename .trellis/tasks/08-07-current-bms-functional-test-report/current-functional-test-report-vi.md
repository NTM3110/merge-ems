# Báo cáo kiểm thử chức năng hiện tại MaxiEMS BMS

## 1. Thông tin báo cáo

| Thuộc tính | Giá trị |
|---|---|
| Phiên bản/release | Chưa ghi nhận |
| Git revision | Chưa ghi nhận |
| Ngày kiểm thử | Chưa thực hiện |
| Người kiểm thử | Chưa ghi nhận |
| Thiết bị/appliance | Chưa ghi nhận |
| Hệ điều hành | Chưa ghi nhận |
| Trình duyệt | Chưa ghi nhận |
| PostgreSQL | Chưa ghi nhận |
| TA/TC hoặc simulator | Chưa ghi nhận |
| Serial bridge | Chưa ghi nhận |

## 2. Phạm vi

Báo cáo này chỉ kiểm thử chức năng hiện có của ứng dụng MaxiEMS BMS. Báo cáo
không bao gồm Discharge Calibration, Asset Management hoặc các chức năng chỉ
được đề xuất trong tài liệu quản lý vòng đời VRLA.

## 3. Quy ước trạng thái

| Trạng thái | Ý nghĩa |
|---|---|
| `PASS` | Đã thực thi và đạt kết quả mong đợi |
| `FAIL` | Đã thực thi và không đạt |
| `PARTIAL` | Chỉ một phần hành vi đạt |
| `BLOCKED` | Không thể thực thi do thiếu điều kiện |
| `NOT RUN` | Chưa thực hiện |
| `NOT AVAILABLE` | Không có trong triển khai chuẩn hiện tại |
| `NOT APPLICABLE` | Không áp dụng cho môi trường kiểm thử |
| `CONFIGURATION-DEPENDENT` | Phụ thuộc cấu hình site |
| `HARDWARE-DEPENDENT` | Phụ thuộc thiết bị thật |
| `SOURCE-VERIFIED` | Chỉ xác nhận từ mã nguồn, chưa test runtime |

## 4. Danh sách chức năng và test case

### 4.1 Thu thập và chất lượng dữ liệu

| ID | Chức năng hiện có | Nội dung cần kiểm thử | Kết quả mong đợi | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|
| DATA-01 | Thu thập điện áp TA | Đọc điện áp từng cell, đúng unit ID, scaling và đơn vị | Giá trị gắn đúng cell, không trộn địa chỉ | `NOT RUN` | |
| DATA-02 | Thu thập nhiệt độ TA | Đọc nhiệt độ từng cell, gồm giá trị null/lỗi | Giá trị hợp lệ được công bố; lỗi có warning | `NOT RUN` | |
| DATA-03 | Thu thập nội trở TA | Đọc nội trở từng cell và kiểm tra scaling | Giá trị µΩ/mΩ nhất quán giữa API và UI | `NOT RUN` | |
| DATA-04 | Thu thập dòng TC | Đọc dòng giàn và giữ nguyên dấu thiết bị | Giá trị và dấu nhất quán với channel TC | `NOT RUN` | |
| DATA-05 | Thu thập ambient TC | Đọc nhiệt độ môi trường | Giá trị đúng đơn vị và timestamp | `NOT RUN` | |
| DATA-06 | Snapshot nguyên tử | So sánh dữ liệu cell/string trong cùng chu kỳ | Không trộn hai generation tính toán | `NOT RUN` | |
| DATA-07 | Thiếu một channel TA | Làm mất V, T hoặc IR của một cell | Giữ giá trị trước cho channel thiếu và gắn warning | `NOT RUN` | |
| DATA-08 | Mất một TA | Ngắt một module TA trong khi các TA khác hoạt động | Cell lỗi có warning; cell khỏe tiếp tục cập nhật | `NOT RUN` | |
| DATA-09 | Mất toàn bộ TA | Ngắt toàn bộ TA nhưng giữ TC | Freshness không được cập nhật từ TC-only cycle | `NOT RUN` | |
| DATA-10 | TC lỗi | Ngắt TC hoặc làm channel TC invalid | Snapshot có TC warning; không che giấu lỗi | `NOT RUN` | |
| DATA-11 | Snapshot stale | Dừng dữ liệu mới ít nhất 60 giây | API/UI trả N/A cho live values và giữ diagnostics | `NOT RUN` | |
| DATA-12 | Khôi phục truyền thông | Khôi phục TA/TC sau lỗi | Dữ liệu mới thay giá trị giữ lại và warning phục hồi | `NOT RUN` | |
| DATA-13 | Không đọc serial từ API | Mở nhiều trang/trình duyệt và quan sát polling | API chỉ đọc snapshot, không tăng Modbus read trực tiếp | `NOT RUN` | |

### 4.2 Tính toán SoC, SoH và giá trị tổng hợp

| ID | Chức năng hiện có | Nội dung cần kiểm thử | Kết quả mong đợi | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|
| CALC-01 | Khởi tạo SoC cell | Cấp điện áp hợp lệ khi chưa có trạng thái trước | SoC được khởi tạo trong khoảng 0–100% | `NOT RUN` | |
| CALC-02 | Cập nhật SoC bằng EKF | Cấp V/I/T hợp lệ qua nhiều chu kỳ | SoC cập nhật ổn định, không vượt 0–100% | `NOT RUN` | |
| CALC-03 | SoC khi thiếu dòng/nhiệt | Làm current hoặc temperature invalid | Không tạo kết quả sai; trạng thái/warning rõ ràng | `NOT RUN` | |
| CALC-04 | SoC toàn giàn | Đối chiếu SoC string với các cell hợp lệ | Giá trị tổng hợp đúng phương pháp hiện tại | `NOT RUN` | |
| CALC-05 | SoH cell theo nội trở | Cấp nội trở bằng, cao và thấp hơn tham chiếu | SoH trong 0–100%, phản ánh công thức hiện tại | `NOT RUN` | |
| CALC-06 | SoH khi IR null/invalid | Làm nội trở thiếu hoặc không hợp lệ | Không phát sinh NaN/Infinity; warning được giữ | `NOT RUN` | |
| CALC-07 | SoH toàn giàn | Đối chiếu SoH string với SoH cell | Tổng hợp chỉ từ giá trị hợp lệ | `NOT RUN` | |
| CALC-08 | Tổng điện áp string | Cộng điện áp các cell hợp lệ | Tổng áp nhất quán API/UI | `NOT RUN` | |
| CALC-09 | Min/max/average voltage | Tạo cell thấp/cao xác định | Đúng giá trị và đúng cell ID min/max | `NOT RUN` | |
| CALC-10 | Min/max/average temperature | Tạo cell nóng/lạnh xác định | Đúng giá trị và đúng cell ID min/max | `NOT RUN` | |
| CALC-11 | Max/average resistance | Tạo cell có IR cao xác định | Đúng giá trị và cell có IR lớn nhất | `NOT RUN` | |
| CALC-12 | Dữ liệu tính toán stale | Để snapshot quá 60 giây | UI không trình bày kết quả cũ như dữ liệu live | `NOT RUN` | |

### 4.3 Quản lý battery string

| ID | Chức năng hiện có | Nội dung cần kiểm thử | Kết quả mong đợi | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|
| STR-01 | Liệt kê string | Đọc danh sách cấu hình hiện tại | Đủ string, metadata và trạng thái | `NOT RUN` | |
| STR-02 | Tạo string | Tạo string hợp lệ trên bridge rỗng | Tạo đúng TA, TC và calculator | `NOT RUN` | |
| STR-03 | ID component | Kiểm tra tên TA/TC/calculator sau tạo | Tuân theo `bmsHuasuTa-strN-cellM`, `bmsHuasuTc-strN`, `ctrlBmsHuasuCalc-strN` | `NOT RUN` | |
| STR-04 | Validation số cell | Thử 0, 1, 200 và 201 cell | Chỉ chấp nhận phạm vi 1–200 | `NOT RUN` | |
| STR-05 | Validation bridge | Bỏ trống hoặc dùng bridge không tồn tại | Request bị từ chối với lỗi rõ ràng | `NOT RUN` | |
| STR-06 | Collision địa chỉ | Tạo string trùng TA hoặc TC unit ID | Không ghi cấu hình xung đột | `NOT RUN` | |
| STR-07 | Cập nhật metadata | Đổi tên, hãng, model hoặc threshold | Không tái tạo TA/TC không cần thiết | `NOT RUN` | |
| STR-08 | Tăng số cell | Tăng cellQty trên string hiện có | Chỉ tạo phần TA tăng thêm | `NOT RUN` | |
| STR-09 | Giảm số cell | Giảm cellQty trên string hiện có | Chỉ xóa phần TA dư | `NOT RUN` | |
| STR-10 | Giữ component | Update không thay đổi cấu trúc | Component object/config không bị tạo lại | `NOT RUN` | |
| STR-11 | Đổi bridge | Chuyển string sang bridge hợp lệ khác | Target được cập nhật nhất quán | `NOT RUN` | |
| STR-12 | Rollback update | Gây lỗi giữa quá trình update | Khôi phục cấu hình trước trong phạm vi hỗ trợ | `NOT RUN` | |
| STR-13 | Xóa string | Xóa một string hoàn chỉnh | Xóa TA, TC, calculator và xác minh không còn bản ghi | `NOT RUN` | |
| STR-14 | Xóa thất bại một phần | Gây lỗi khi xóa một component | API báo lỗi và không tuyên bố xóa thành công | `NOT RUN` | |

### 4.4 Readiness diagnostics

| ID | Chức năng hiện có | Nội dung cần kiểm thử | Kết quả mong đợi | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|
| RDY-01 | Operation ID | Create/update string | Mỗi thao tác có operation ID riêng | `NOT RUN` | |
| RDY-02 | ConfigAdmin milestone | Theo dõi sau khi ghi cấu hình | Ghi đúng thời điểm hoàn tất ConfigAdmin | `NOT RUN` | |
| RDY-03 | Component availability | Theo dõi TA, TC và calculator | Phân biệt component có mặt và chưa có mặt | `NOT RUN` | |
| RDY-04 | Tiến độ TA | Một số TA đọc thành công, số khác lỗi | Danh sách success/pending/failed đúng cell ID | `NOT RUN` | |
| RDY-05 | Tiến độ TC | TC chưa đọc, đọc thành công hoặc lỗi | Trạng thái và timestamp đúng | `NOT RUN` | |
| RDY-06 | Complete snapshot | Tất cả component sẵn sàng và có snapshot mới | Chỉ nhận snapshot sau barrier của operation | `NOT RUN` | |
| RDY-07 | Complete read | Tất cả TA/TC có fresh evidence | `completeReadAt` chỉ có sau đủ fresh read | `NOT RUN` | |
| RDY-08 | Partial snapshot | Component sẵn sàng nhưng một số TA chưa đọc | Có thể hiển thị snapshot cảnh báo; không giả là complete read | `NOT RUN` | |
| RDY-09 | Snapshot cũ | Update string khi calculator còn snapshot cũ | Snapshot trước operation không được chấp nhận | `NOT RUN` | |
| RDY-10 | Shape mismatch | Snapshot số cell khác cấu hình | Live data bị ẩn và báo configuration mismatch | `NOT RUN` | |
| RDY-11 | Calculator reset | Update làm sequence calculator giảm/reset | Barrier được rebase và chờ publication tiếp theo | `NOT RUN` | |
| RDY-12 | Elapsed/progress UI | Quan sát trang string khi readiness đang chạy | UI hiển thị tiến độ và thời gian, không báo ready sớm | `NOT RUN` | |

### 4.5 Dashboard, trang chi tiết và cảnh báo hiện có

| ID | Chức năng hiện có | Nội dung cần kiểm thử | Kết quả mong đợi | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|
| UI-01 | Dashboard polling | Mở Dashboard trong nhiều chu kỳ | Dữ liệu cập nhật khoảng 15 giây/lần | `NOT RUN` | |
| UI-02 | Trạng thái kết nối | Làm string connected/disconnected/stale | Trạng thái hiển thị đúng và không giữ màu xanh sai | `NOT RUN` | |
| UI-03 | Dashboard SoC/SoH | Đối chiếu với API | Giá trị và N/A nhất quán | `NOT RUN` | |
| UI-04 | Điều hướng string | Chọn string trên Dashboard | Mở đúng trang chi tiết string | `NOT RUN` | |
| UI-05 | Bảng cell | Đối chiếu cell ID và V/T/IR/SoC/SoH | Đủ cell theo cấu hình, đúng thứ tự | `NOT RUN` | |
| UI-06 | Biểu đồ voltage/IR | Kiểm tra điểm dữ liệu và tooltip | Đúng cell, scale và dữ liệu null | `NOT RUN` | |
| UI-07 | Biểu đồ temperature | Kiểm tra cell nóng/lạnh và tooltip | Nhất quán với bảng cell | `NOT RUN` | |
| UI-08 | Biểu đồ SoC/SoH | Kiểm tra giá trị 0–100% | Nhất quán với bảng và API | `NOT RUN` | |
| UI-09 | Browser print | In trang chi tiết string | Nội dung chính không bị cắt hoặc mất nhãn | `NOT RUN` | |
| UI-10 | Responsive desktop/mobile | Kiểm tra hai phía breakpoint 768px | Không tràn ngang, thao tác vẫn khả dụng | `NOT RUN` | |
| ALM-01 | Low voltage hiện tại | Cell thấp hơn threshold cấu hình | Cell/string được đánh dấu cảnh báo | `NOT RUN` | |
| ALM-02 | High voltage hiện tại | Cell cao hơn threshold cấu hình | Cell/string được đánh dấu cảnh báo | `NOT RUN` | |
| ALM-03 | High temperature hiện tại | Cell cao hơn threshold tuyệt đối | Cell/string được đánh dấu cảnh báo | `NOT RUN` | |
| ALM-04 | High resistance hiện tại | Cell cao hơn threshold cấu hình | Cell/string được đánh dấu cảnh báo | `NOT RUN` | |
| ALM-05 | Threshold disabled | Tắt một threshold | Không phát sinh alarm tương ứng | `NOT RUN` | |
| ALM-06 | Missing/stale warning | Làm mất TA/TC hoặc để snapshot stale | UI hiển thị warning/N/A rõ ràng | `NOT RUN` | |
| ALM-07 | Khôi phục cảnh báo | Đưa giá trị trở về bình thường | Trạng thái hiển thị trở về bình thường | `NOT RUN` | |

Giới hạn hiện tại: cảnh báo UI không có acknowledgement, lịch sử sự kiện hoặc
workflow xử lý alarm. Không được báo cáo các chức năng này là đã triển khai.

### 4.6 Email cảnh báo

| ID | Chức năng hiện có | Nội dung cần kiểm thử | Kết quả mong đợi | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|
| MAIL-01 | Đọc cấu hình SMTP | Mở trang Email Alerts | Trả cấu hình nhưng không trả password | `NOT RUN` | |
| MAIL-02 | Lưu SMTP | Lưu host, port, security, username, sender, recipients | Dữ liệu hợp lệ được lưu trong PostgreSQL | `NOT RUN` | |
| MAIL-03 | Giữ password cũ | Save với password bỏ trống | Secret đã lưu không bị xóa | `NOT RUN` | |
| MAIL-04 | Validation SMTP | Thử header control chars và cấu hình thiếu | Request bị từ chối trước khi kết nối | `NOT RUN` | |
| MAIL-05 | Plain/STARTTLS/TLS | Kiểm tra ba chế độ transport | Hành vi đúng policy; auth không dùng plain không an toàn | `NOT RUN` | |
| MAIL-06 | Test email | Gửi tới SMTP relay kiểm thử | UI/API báo đúng thành công hoặc lỗi đã redacted | `NOT RUN` | |
| MAIL-07 | High resistance email | Kích hoạt threshold hiện có | Gửi một email active khi runtime wiring hợp lệ | `NOT RUN` | |
| MAIL-08 | High temperature email | Kích hoạt threshold hiện có | Gửi một email active khi runtime wiring hợp lệ | `NOT RUN` | |
| MAIL-09 | Low/high voltage email | Kích hoạt từng threshold | Gửi đúng category và string/cell | `NOT RUN` | |
| MAIL-10 | Missing/stale email | Làm calculator/snapshot/cell unavailable | Gửi cảnh báo thiếu hoặc stale data | `NOT RUN` | |
| MAIL-11 | Recovery email | Khôi phục điều kiện alarm | Gửi một recovery nếu policy được bật | `NOT RUN` | |
| MAIL-12 | Reminder | Giữ alarm active qua reminder interval | Chỉ gửi lại sau thời gian cấu hình | `NOT RUN` | |
| MAIL-13 | Restart persistence | Restart Edge khi alarm active | Không gửi trùng trước reminder interval | `NOT RUN` | |
| MAIL-14 | SMTP failure isolation | Làm SMTP timeout/thất bại | Ghi lỗi redacted; BMS polling vẫn tiếp tục | `NOT RUN` | |
| MAIL-15 | Admin authorization | Gọi get/save/test/status bằng non-admin | Tất cả thao tác bị từ chối | `NOT RUN` | |

### 4.7 Xác thực, session, site và điều hướng

| ID | Chức năng hiện có | Nội dung cần kiểm thử | Kết quả mong đợi | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|
| AUTH-01 | Platform readiness | Start UI khi PostgreSQL chưa sẵn sàng | Login hiển thị unavailable, không báo sai mật khẩu | `NOT RUN` | |
| AUTH-02 | Readiness recovery | PostgreSQL sẵn sàng sau khi UI đã mở | Login tự được bật không cần reload | `NOT RUN` | |
| AUTH-03 | Login thành công | Dùng tài khoản hợp lệ | Tạo session và vào Dashboard | `NOT RUN` | |
| AUTH-04 | Login thất bại | Sai username/password | Không tạo session; thông báo phù hợp | `NOT RUN` | |
| AUTH-05 | Token persistence | Refresh trang sau login | Session hợp lệ tiếp tục được xác thực | `NOT RUN` | |
| AUTH-06 | Token sai/hết hạn | Sửa hoặc để token hết hạn | Route bảo vệ đưa về login | `NOT RUN` | |
| AUTH-07 | Logout | Logout rồi dùng lại token | Token bị thu hồi và không truy cập app | `NOT RUN` | |
| AUTH-08 | Đổi mật khẩu | Đổi bằng mật khẩu cũ đúng/sai | Chỉ đổi khi hợp lệ; session liên quan được xử lý đúng | `NOT RUN` | |
| AUTH-09 | Route guard | Mở URL app khi chưa login | Không hiển thị dữ liệu bảo vệ | `NOT RUN` | |
| AUTH-10 | Admin role | Gọi thao tác admin bằng operator/viewer | Bị từ chối với lỗi permission | `NOT RUN` | |
| SITE-01 | Tên site mặc định | Database chưa có siteName | Trả `My Monitoring Site` | `NOT RUN` | |
| SITE-02 | Cập nhật tên site | Admin lưu tên có khoảng trắng đầu/cuối | Trim, giới hạn 120 ký tự và persist | `NOT RUN` | |
| SITE-03 | Quyền sửa site | Non-admin gọi set | Bị từ chối | `NOT RUN` | |
| NAV-01 | Sidebar desktop | Thu gọn, reload và mở rộng | Preference được giữ; link vẫn truy cập được | `NOT RUN` | |
| NAV-02 | Drawer mobile | Mở/đóng drawer và resize | Không thay đổi preference desktop | `NOT RUN` | |
| NAV-03 | Accessibility | Dùng keyboard khi sidebar thu gọn | Có label/title và focus khả dụng | `NOT RUN` | |

### 4.8 Serial, Ethernet và Wi-Fi

| ID | Chức năng hiện có | Nội dung cần kiểm thử | Kết quả mong đợi | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|
| COM-01 | Liệt kê serial bridge | Đọc bridge hiện có | Trả ID, port và communication settings | `NOT RUN` | |
| COM-02 | Cập nhật serial | Đổi baud/data bits/parity/stop bits | Config được lưu và component áp dụng | `NOT RUN` | |
| COM-03 | Validation serial | Gửi giá trị không hỗ trợ | Request bị từ chối rõ ràng | `NOT RUN` | |
| COM-04 | Giới hạn serial UI | Kiểm tra create/delete/device-path | Không trình bày như chức năng hiện có | `NOT RUN` | |
| NET-01 | Liệt kê wan0/wan1 | Một port connected, một port disconnected | Cả hai vẫn xuất hiện với trạng thái riêng | `NOT RUN` | |
| NET-02 | Physical availability | Interface tồn tại nhưng không carrier | `available=true`, `connected=false` | `NOT RUN` | |
| NET-03 | DHCP | Admin lưu DHCP | Managed profile được tạo/update và activate | `NOT RUN` | |
| NET-04 | Static IP | Lưu IP/prefix/gateway/DNS hợp lệ | Profile chứa đúng giá trị và activate | `NOT RUN` | |
| NET-05 | Validation network | IP/prefix/gateway/DNS sai | Không thay đổi profile | `NOT RUN` | |
| NET-06 | Interface allow-list | Gửi logical ID ngoài wan0/wan1 | Bị từ chối trước helper | `NOT RUN` | |
| NET-07 | Duplicate/wrong profile | Tạo profile trùng hoặc bound sai interface | Bị từ chối không sửa profile | `NOT RUN` | |
| NET-08 | Network authorization | Non-admin gọi update | Bị từ chối | `NOT RUN` | |
| WIFI-01 | Wi-Fi status | Đọc trạng thái helper/interface | Trả trạng thái hoặc lỗi rõ ràng | `NOT RUN` | |
| WIFI-02 | Wi-Fi scan | Quét SSID/BSSID | Trả danh sách mạng và signal | `NOT RUN` | |
| WIFI-03 | Wi-Fi connect | Kết nối với password kiểm thử | Password chỉ truyền qua stdin | `NOT RUN` | |
| WIFI-04 | Secret redaction | Kiểm tra process args và logs | Không xuất hiện password | `NOT RUN` | |

### 4.9 Maintenance, reboot và bàn phím kiosk

| ID | Chức năng hiện có | Nội dung cần kiểm thử | Kết quả mong đợi | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|
| MNT-01 | IR scan | Scan dải unit ID hợp lệ | Đọc đúng FC3 register 1..3 và IR ở index 2 | `NOT RUN` | |
| MNT-02 | IR range validation | Dải ngoài 1..247 hoặc start>end | Từ chối trước khi dừng bridge | `NOT RUN` | |
| MNT-03 | IR activation | Kích hoạt và poll IR | Trạng thái/progress đúng, bridge được khôi phục | `NOT RUN` | |
| MNT-04 | TC range read | Đọc register range TC | Trả đúng raw value | `NOT RUN` | |
| MNT-05 | TC range write | Ghi, retry và readback | Chỉ thành công khi readback khớp | `NOT RUN` | |
| MNT-06 | TC current read | Lấy mẫu register current | Trả raw decimal/hex, signed raw và amps | `NOT RUN` | |
| MNT-07 | TC calibration | Ghi calibration và lấy 20 mẫu | Log đủ sample hoặc lỗi từng lần đọc | `NOT RUN` | |
| MNT-08 | TC input validation | Fractional/out-of-range/NaN | Bị từ chối trước khi bắt đầu task | `NOT RUN` | |
| MNT-09 | Exclusive serial | Bắt đầu task thứ hai khi task trước đang cleanup | Task mới bị từ chối | `NOT RUN` | |
| MNT-10 | Bridge restoration | Gây lỗi giữa maintenance | Connection đóng và bridge trở về trạng thái trước | `NOT RUN` | |
| MNT-11 | Stop maintenance | Stop task đang chạy | Task dừng an toàn sau cleanup | `NOT RUN` | |
| SYS-01 | Reboot | Admin gọi reboot | Chỉ chạy `systemctl reboot --no-block` | `NOT RUN` | |
| SYS-02 | Reboot authorization | Non-admin gọi reboot | Bị từ chối | `NOT RUN` | |
| KBD-01 | Login keyboard | Login gọi layout normal khi chưa auth | Được phép; dialer/hide không bị mở trái phép | `NOT RUN` | |
| KBD-02 | Authenticated keyboard | Gọi normal/dialer/hide sau login | Layout đúng loại input | `NOT RUN` | |
| KBD-03 | Single keyboard process | Chuyển layout liên tục | Tối đa một process keyboard tồn tại | `NOT RUN` | |
| KIOSK-01 | Sway/Chromium startup | Reboot appliance có kiosk enabled | Tự login tty1 và mở đúng một Chromium | `NOT RUN` | |
| KIOSK-02 | Keyring-free startup | Khởi động kiosk sạch | Không xuất hiện password/keyring prompt | `NOT RUN` | |

### 4.10 BMS Modbus/TCP

| ID | Chức năng hiện có | Nội dung cần kiểm thử | Kết quả mong đợi | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|
| MB-01 | Server availability | Kết nối port 1502, unit ID 1 | Server trả FC4 khi component enabled | `NOT RUN` | |
| MB-02 | Cell register mapping | Đọc cell 1 và cell 110 | Đúng địa chỉ, scaling và dữ liệu UI/API | `NOT RUN` | |
| MB-03 | String stride | Đọc cùng offset ở hai string | Mỗi block cách nhau 10.000 register | `NOT RUN` | |
| MB-04 | Aggregate registers | Đọc voltage/current/T/SoC/SoH | Nhất quán với cùng snapshot | `NOT RUN` | |
| MB-05 | Sentinel | Đọc dữ liệu null/unrepresentable | Trả `0xFFFF` | `NOT RUN` | |
| MB-06 | Alarm register | Tạo partial/stale/missing state | Register phản ánh availability warning | `NOT RUN` | |
| MB-07 | Read-only | Thử write request | Write bị từ chối | `NOT RUN` | |
| MB-08 | Unsupported address/function | Đọc ngoài map hoặc FC không hỗ trợ | Trả exception phù hợp | `NOT RUN` | |
| MB-09 | Giới hạn 110 cell | Cấu hình string trên 110 cell | Báo cáo rõ cell trên 110 không có slot Modbus | `NOT RUN` | |

### 4.11 Cài đặt, nâng cấp và runtime appliance

| ID | Chức năng hiện có | Nội dung cần kiểm thử | Kết quả mong đợi | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|
| DEP-01 | Release packaging | Build release | Có Edge JAR, UI, helper, metadata và checksum | `NOT RUN` | |
| DEP-02 | Loại runtime data | Kiểm tra archive | Không có secret, RRD data, node_modules hoặc cache | `NOT RUN` | |
| DEP-03 | Fresh install | Cài trên target sạch | Cài Java/Edge/UI/PostgreSQL và seed tối thiểu | `NOT RUN` | |
| DEP-04 | Fresh seed serial | Kiểm tra config mới | Có modbus0/1/2 đúng device path | `NOT RUN` | |
| DEP-05 | Fresh seed BMS | Kiểm tra config mới | Không có string, TA, TC hoặc calculator site-specific | `NOT RUN` | |
| DEP-06 | PostgreSQL bootstrap | Target chưa có PostgreSQL | Cài/start và chỉ tạo role/database còn thiếu | `NOT RUN` | |
| DEP-07 | Config preservation | Target có config/file/symlink | Không ghi đè nội dung đang có | `NOT RUN` | |
| DEP-08 | Upgrade | Nâng version trên installation hiện có | Giữ runtime config/data và chạy migration trước deploy | `NOT RUN` | |
| DEP-09 | Migration order | Có nhiều migration hợp lệ | Chạy theo fixed-width lexical order | `NOT RUN` | |
| DEP-10 | Migration failure | Một migration lỗi | Dừng trước shared deployment và giữ Edge stopped | `NOT RUN` | |
| DEP-11 | Migration idempotence | Chạy mỗi migration hai lần | Không hỏng dữ liệu hoặc tạo bản ghi trùng | `NOT RUN` | |
| DEP-12 | Edge systemd | Start/stop/restart/crash Edge | Service và watchdog/restart đúng cấu hình | `NOT RUN` | |
| DEP-13 | Nginx SPA | Mở `/`, `/login`, `/dashboard` trực tiếp | HTTP 200 và trả SPA entry | `NOT RUN` | |
| DEP-14 | WebSocket | Kết nối port 8085 | RPC hoạt động; timeout phân biệt backend error | `NOT RUN` | |
| DEP-15 | Schema readiness | Edge process chạy nhưng thiếu table | Deployment verify phải thất bại | `NOT RUN` | |
| DEP-16 | Deployment log | Gây lỗi có chứa thông tin nhạy cảm giả lập | Log bị giới hạn và redacted | `NOT RUN` | |
| DEP-17 | Appliance verify | Chạy `deploy/verify.sh` trên target | Xác minh service, port, schema và file runtime | `NOT RUN` | |

## 5. Chức năng hiện có nhưng không khả dụng trong triển khai chuẩn

Các mục sau không nằm trong ma trận PASS của phiên bản hiện tại:

| Chức năng | Trạng thái mặc định | Lý do |
|---|---|---|
| Historical telemetry trên UI | `NOT AVAILABLE` | Service frontend hiện trả danh sách lịch sử rỗng |
| CSV range export | `NOT AVAILABLE` | Gọi REST endpoint không có trong appliance chuẩn |
| Configuration import/export | `NOT AVAILABLE` | `/rest/csv_export` không được triển khai/proxy |
| Factory reset từ UI | `NOT AVAILABLE` | `/rest/reset` không được triển khai/proxy |
| Thermal camera data | `NOT AVAILABLE` | Chỉ có trạng thái UI local, không có API/hardware data |
| Alarm acknowledgement/history | `NOT AVAILABLE` | Chưa có alarm lifecycle server-side |
| GPIO alarm output tự động | `NOT AVAILABLE` | Không có writer nối live BMS alarm với GPIO |
| Tạo/xóa serial bridge từ UI | `NOT AVAILABLE` | Frontend service chủ động không hỗ trợ |

## 6. Lệnh xác minh dự kiến

```bash
# Frontend
cd maxicom-bms-svelte
npm ci
npm run check
npm run build

# OpenEMS Edge
cd maxiems
./gradlew testEdge
./gradlew buildEdge

# Deployment source tests
cd ..
bash deploy/tests/test-appliance-bootstrap.sh
bash deploy/tests/test-migration-runner.sh
bash deploy/tests/test-003-add-modbus2-dual-wan.sh
bash deploy/tests/test-keyboard-deployment.sh
bash maxiems/scripts/tests/test-netcfg.sh

# Chỉ chạy trên appliance mục tiêu
sudo ./deploy/verify.sh
```

## 7. Giới hạn khi kết luận

- Mã nguồn tồn tại không đồng nghĩa chức năng đã `PASS`.
- Release mới mặc định không có battery string; string phải được tạo sau cài đặt.
- Kiểm thử TA/TC, maintenance, Wi-Fi, GPIO, kiosk và reboot phụ thuộc phần cứng.
- SoC/SoH test xác nhận luồng xử lý phần mềm, không chứng nhận độ chính xác điện hóa.
- Partial data có thể giữ giá trị cũ kèm warning; giá trị khác null không mặc nhiên là fresh.
- PostgreSQL là điều kiện bắt buộc cho xác thực platform, site và email.
- Role enforcement hiện không đồng nhất ở mọi API; báo cáo phải ghi đúng hành vi quan sát được.
- Modbus/TCP chỉ có 110 slot cell mỗi string dù lifecycle chấp nhận tối đa 200 cell.
- Không dùng file RRD hoặc dữ liệu sinh tự động làm một chức năng ứng dụng.

## 8. Tổng hợp kết quả

| Trạng thái | Số lượng |
|---|---:|
| PASS | 0 |
| FAIL | 0 |
| PARTIAL | 0 |
| BLOCKED | 0 |
| NOT RUN | Chưa tổng hợp |
| NOT AVAILABLE | 8 |
| HARDWARE-DEPENDENT | Chưa tổng hợp |
| CONFIGURATION-DEPENDENT | Chưa tổng hợp |

Kết luận hiện tại: báo cáo mới được tạo ở trạng thái kế hoạch kiểm thử. Chưa có
test case nào được đánh dấu `PASS` cho đến khi có bằng chứng thực thi.
