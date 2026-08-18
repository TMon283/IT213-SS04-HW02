# Thiết kế dữ liệu bóc tách sự cố tài xế

## 1. Kết luận lựa chọn

Chọn **phương án 2: `BeanOutputConverter` tạo `IncidentExtraction` record, sau đó `IncidentReportMapper` kiểm tra/chuyển đổi và cuối cùng mới tạo `IncidentReport` JPA Entity**.

Luồng dữ liệu được tách thành các ranh giới rõ ràng:

```text
Tin nhắn không tin cậy
        ↓ LLM
JSON không tin cậy
        ↓ BeanOutputConverter
IncidentExtraction (ảnh chụp bất biến của kết quả AI)
        ↓ IncidentReportMapper (chuẩn hóa + kiểm tra + báo lỗi)
IncidentReport (đã thỏa bất biến nghiệp vụ)
        ↓ JPA/Hibernate
Database (ràng buộc bảo vệ cuối cùng)
```

DTO không phải là bản sao vô ích của Entity. Hai lớp đại diện cho hai mức độ tin cậy khác nhau: `IncidentExtraction` là dữ liệu bên ngoài chưa được tin cậy, còn `IncidentReport` là trạng thái nghiệp vụ đã được chấp nhận để lưu.

Mã nguồn liên quan:

- `src/main/java/com/example/ss04hw02/incident/IncidentExtraction.java`: record đích của `BeanOutputConverter`.
- `src/main/java/com/example/ss04hw02/incident/IncidentReport.java`: JPA Entity.
- `src/main/java/com/example/ss04hw02/incident/IncidentReportMapper.java`: anti-corruption layer giữa AI và miền nghiệp vụ.
- `IncidentType.java`, `IncidentSeverity.java`: kiểu miền được lưu bằng tên, không lưu ordinal.
- `IncidentValidationException.java`: trả về đồng thời toàn bộ lỗi bóc tách.

## 2. So sánh hai phương án

| Tiêu chí | Phương án 1: LLM → Entity | Phương án 2: LLM → Record DTO → Mapper → Entity |
|---|---|---|
| Số lớp/mã ban đầu | Ít lớp, không cần mapper | Nhiều mã hơn do DTO và mapper |
| Biên tin cậy | Dữ liệu AI đi thẳng vào mô hình persistence | Dữ liệu AI bị giữ tại DTO và phải qua cổng kiểm tra |
| Đóng gói | Thường phải mở constructor/setter của Entity cho converter | Record có canonical constructor; Entity giữ constructor nghiệp vụ riêng và không có setter công khai |
| Trường do hệ thống quản lý | `id`, `version`, timestamp có thể bị đưa nhầm vào schema/prompt hoặc bị bind | DTO hoàn toàn không khai báo các trường này nên AI không thể gán chúng |
| `null`/giá trị thiếu | Thường chỉ vỡ muộn ở Hibernate/DB khi flush | Mapper phân biệt trường bắt buộc/tùy chọn và báo lỗi trước persistence |
| Sai kiểu enum/thời gian | Converter có thể fail toàn bộ với lỗi kỹ thuật khó hiểu | DTO giữ chuỗi thô; mapper hỗ trợ bí danh tiếng Việt và tạo lỗi theo tên trường |
| Thay đổi schema DB | Dễ làm thay đổi prompt/JSON contract ngoài ý muốn | Contract AI và schema DB tiến hóa độc lập |
| Test | Muốn test extraction thường phải kéo theo chi tiết Entity/JPA | Test conversion, validation và persistence độc lập được |
| Theo dõi lỗi AI | Giá trị thô dễ bị mất sau khi bind sang kiểu miền | DTO giữ nguyên giá trị thô để log/review (cần che PII khi log production) |
| Chi phí dài hạn | Ít mã lúc đầu nhưng coupling cao | Có chi phí mapping, đổi lại ranh giới và trách nhiệm rõ ràng |

### 2.1. Phương án 1 — bóc tách trực tiếp vào JPA Entity

#### Ưu điểm

1. **Đơn giản đối với prototype**: ít lớp, ít phép gán, nhanh dựng bản demo CRUD nhỏ.
2. **Không có nguy cơ quên ánh xạ một trường** giữa DTO và Entity vì chỉ có một mô hình.
3. **Ít chi phí CPU không đáng kể**: không tạo thêm DTO rồi Entity. Tuy nhiên trong hệ thống gọi LLM và DB, chi phí này gần như không có ý nghĩa so với network/database I/O.

#### Nhược điểm dưới góc nhìn defensive programming

1. **Trộn dữ liệu không tin cậy với trạng thái được tin cậy**. LLM có thể trả thiếu trường, thêm trường, sai enum, thời gian mơ hồ, chuỗi quá dài hoặc `confidence = NaN/1.5`. Nếu converter tạo Entity trực tiếp, object nhìn bề ngoài đã là một đối tượng miền dù chưa hề qua kiểm tra nghiệp vụ.
2. **Lỗi xuất hiện muộn và tốn kém hơn**. `@Column(nullable = false)` chủ yếu mô tả mapping/DDL; nó không thay thế kiểm tra đầu vào có thông báo tốt. Nhiều lỗi chỉ xuất hiện ở `persist`/`flush` hoặc từ database, làm rollback transaction và thường trả về `ConstraintViolationException`/`DataIntegrityViolationException` thay vì lỗi theo ngữ cảnh CRM.
3. **Mass assignment cho trường nội bộ**. Nếu metadata Entity được dùng để sinh JSON schema, các thuộc tính như `id`, `version`, `createdAt`, quan hệ hoặc trạng thái duyệt có nguy cơ xuất hiện trong contract. Một `id` do AI gán có thể khiến Hibernate hiểu sai trạng thái transient/detached hoặc gây xung đột khóa. Có thể dùng `@JsonIgnore`, mixin hoặc custom schema để giảm rủi ro, nhưng đó là các ngoại lệ phải duy trì trên lớp persistence.
4. **Partial initialization**. Bean-style binding thường gọi constructor rỗng rồi gán từng property. Trong khoảng đó Entity tồn tại ở trạng thái không hợp lệ; setter công khai cũng cho phép code khác tiếp tục phá bất biến sau khi tạo.
5. **Mất dữ liệu thô phục vụ chẩn đoán**. Khi parse trực tiếp `"Va chạm"` sang enum hoặc chuỗi thời gian sang `Instant`, lỗi conversion có thể xảy ra trước khi ứng dụng tạo được thông báo nghiệp vụ hoặc lưu giá trị thô để review.

#### Nhược điểm về đóng gói và coupling

1. Entity bị buộc phục vụ đồng thời ba vai trò: JSON contract của LLM, mô hình nghiệp vụ và mô hình database. Một thay đổi database như thêm `@Version`, quan hệ lazy hay đổi tên thuộc tính có thể vô tình làm đổi schema gửi cho LLM.
2. Để Jackson/converter bind theo kiểu JavaBean, nhóm phát triển dễ thêm constructor `public` và setter cho mọi trường (đặc biệt khi dùng Lombok `@Data`). Điều này làm `id`, timestamp và trạng thái nội bộ có thể bị sửa từ bất kỳ lớp nào.
3. Entity managed có dirty checking và có thể chứa lazy proxy. Đưa nó qua converter/serialization làm tăng rủi ro truy vấn ngoài ý muốn, vòng lặp quan hệ và `LazyInitializationException` khi mô hình phát triển phức tạp.

#### Xung đột với JPA/Hibernate

- JPA cần constructor không tham số có mức truy cập `public` hoặc `protected`. Constructor này tồn tại cho provider, không phải bằng chứng rằng object đã hợp lệ. Converter cũng có thể tận dụng nó và tạo Entity nửa hoàn chỉnh.
- Entity nên không `final` và các thành phần cần proxy không nên `final`. Java record lại mặc định là `final`, các component là final và chỉ có canonical constructor, vì vậy record phù hợp làm DTO nhưng không phù hợp làm Entity JPA portable.
- `@GeneratedValue` yêu cầu ứng dụng để `id` ở trạng thái `null` trước khi persist. Một contract cho AI không nên có quyền nhìn thấy hoặc điền ID.
- Dùng primitive như `double confidence` làm mất phân biệt giữa “AI không trả kết quả” và giá trị thực `0.0`. Kiểu wrapper `Double` ở DTO và `BigDecimal` nullable ở Entity giữ được ngữ nghĩa thiếu dữ liệu.

Phương án 1 có thể chấp nhận cho demo rất nhỏ nếu Entity không có trường nhạy cảm, contract được whitelist riêng, có validation bắt buộc trước persist và không tái sử dụng Entity làm API response. Nhưng khi đã thêm whitelist/custom converter/validation layer, lợi thế “không cần DTO” giảm đáng kể.

### 2.2. Phương án 2 — record DTO trung gian

#### Ưu điểm

1. **Ranh giới tin cậy rõ ràng**. `IncidentExtraction` chỉ nói “AI đã trả những giá trị này”, không nói các giá trị đã đúng.
2. **Bất biến theo cấu trúc**. Record không có setter; sau khi `BeanOutputConverter` gọi canonical constructor, kết quả là một snapshot không bị thay đổi giữa các bước kiểm tra.
3. **Whitelist theo thiết kế**. DTO chỉ chứa các trường AI được phép cung cấp. `id`, `version`, `createdAt` và `updatedAt` không nằm trong JSON schema nên không thể bị mass assignment.
4. **Fail fast với lỗi có ích**. Mapper gom nhiều lỗi trong một lần: thiếu tên/biển số/mô tả, loại sự cố không hỗ trợ, thời gian thiếu offset và confidence ngoài `[0,1]`. Hệ thống có thể yêu cầu người dùng bổ sung tất cả trường thay vì sửa từng lỗi qua nhiều vòng.
5. **Chuẩn hóa tập trung**. Mapper trim/gộp khoảng trắng, viết hoa biển số, bỏ dấu khi so khớp bí danh enum tiếng Việt, đổi thời gian có offset sang UTC `Instant`, đổi `Double` sang `BigDecimal(4,3)`.
6. **Bảo toàn bất biến Entity**. Entity chỉ được tạo bằng `IncidentReport.create(...)`; constructor nghiệp vụ private kiểm tra lại các trường cốt lõi. Đây là lớp phòng thủ thứ hai nếu sau này có mapper khác.
7. **Tiến hóa độc lập**. Có thể đổi database, thêm quan hệ hoặc trường audit mà không đổi prompt. Ngược lại, có thể đổi cách LLM biểu diễn loại sự cố mà không migration database.

#### Nhược điểm và cách kiểm soát

1. **Boilerplate/duplication**: có thêm record và mapper. Giảm rủi ro bằng test mapper; không nên dùng mapper sinh tự động cho các quy tắc có ý nghĩa như timezone, enum hay confidence.
2. **Nguy cơ quên trường mới**: khi thêm component, cần cập nhật mapper và test. Có thể dùng test contract hoặc MapStruct cho phần ánh xạ cơ học, nhưng validation nghiệp vụ vẫn nên viết rõ.
3. **Hai cấp validation**: cần quy định rõ validation hình dạng ở biên và invariant trong Entity để tránh logic mâu thuẫn. Trong triển khai này mapper tạo lỗi thân thiện, còn factory của Entity là chốt chặn tối thiểu.
4. **Record constructor khớp contract**: tên component là tên JSON; đổi tên cần quản lý version/annotation. Record không cần constructor mặc định vì nó không phải Entity và `BeanOutputConverter`/Jackson hỗ trợ canonical constructor.

## 3. Các quyết định kỹ thuật trong mã nguồn

### `IncidentExtraction`

- Chín component chỉ mô tả dữ liệu AI có thể bóc tách.
- Các giá trị giàu tính nhập liệu (`incidentType`, `severity`, `occurredAt`) được giữ dưới dạng `String`. Nếu khai báo enum/`Instant` ngay tại DTO, converter sẽ loại toàn bộ JSON trước khi mapper có thể hiểu bí danh tiếng Việt hoặc tạo lỗi phù hợp.
- `Double confidence` là wrapper để `null` có nghĩa “AI không cung cấp độ tin cậy”.
- Record không thực hiện nghiệp vụ trong constructor; nhiệm vụ của nó là giữ trung thực output thô.

### `IncidentReportMapper`

- Kiểm tra `null` cho chính DTO.
- Phân biệt trường bắt buộc (`driverName`, `vehiclePlate`, `description`, `incidentType`, `severity`, `occurredAt`) và tùy chọn (`driverPhone`, `location`, `confidence`).
- Kiểm tra độ dài trước khi chạm database.
- Yêu cầu timestamp ISO-8601 có offset, tránh tự đoán múi giờ của tin nhắn. Giá trị `2026-08-18T12:30:00+07:00` được lưu thành `2026-08-18T05:30:00Z`.
- Chỉ chấp nhận confidence hữu hạn trong `[0,1]`.
- Gom lỗi vào `IncidentValidationException` thay vì fail ở lỗi đầu tiên.

### `IncidentReport`

- Là class thường, không phải record và không final, phù hợp với Hibernate.
- Có constructor rỗng `protected` đúng yêu cầu JPA; application code không dùng constructor này.
- Dùng `@Access(AccessType.FIELD)`, vì vậy Hibernate truy cập field trực tiếp và Entity không cần setter công khai.
- `id` dùng `Long` + `IDENTITY`, giữ `null` trước persist và không có setter. Test xác nhận H2/Hibernate sinh `id = 1`.
- `@Version Long version` hỗ trợ optimistic locking, ngăn ghi đè im lặng khi hai transaction cùng sửa một incident.
- Enum dùng `EnumType.STRING`; thêm/sắp xếp lại enum không làm sai dữ liệu như `ORDINAL`.
- `driverPhone`, `location`, `aiConfidence` nullable vì AI có thể hợp lệ nhưng chưa tìm thấy chúng. Các trường bắt buộc có cả kiểm tra ở mapper/factory và `nullable = false` ở database.
- `createdAt`/`updatedAt` do callback JPA quản lý, không nhận từ AI.
- Không sinh `equals/hashCode` dựa trên toàn bộ mutable fields và không dùng Lombok `@Data`, tránh setter ngoài ý muốn cũng như lỗi identity trước/sau persist.

## 4. Minh chứng chạy thực tế

Lệnh chạy tại thư mục gốc dự án:

```powershell
.\gradlew.bat clean test --console=plain
```

Môi trường lần chạy cuối: Java 17.0.18, Spring Boot 4.1.0, Hibernate ORM 7.4.1.Final, H2 2.4.240. Integration test khởi động toàn bộ Spring context, tạo `EntityManagerFactory`, chuyển JSON giả lập output LLM bằng **`BeanOutputConverter<IncidentExtraction>`**, map, persist và flush thật xuống H2. Test thứ hai chứng minh dữ liệu sai bị chặn trước persistence.

Log console thực tế (rút gọn các dòng không liên quan, nội dung kết quả giữ nguyên):

```text
:: Spring Boot ::                (v4.1.0)

2026-08-18T20:14:01.044+07:00  INFO ... Starting Ss04Hw02ApplicationTests using Java 17.0.18
2026-08-18T20:14:02.993+07:00  INFO ... Processing PersistenceUnitInfo [name: default]
2026-08-18T20:14:03.094+07:00  INFO ... Hibernate ORM core version 7.4.1.Final
2026-08-18T20:14:04.357+07:00  INFO ... Added connection conn0: url=jdbc:h2:mem:incidentdb user=SA
2026-08-18T20:14:05.465+07:00  INFO ... Initialized JPA EntityManagerFactory for persistence unit 'default'
2026-08-18T20:14:07.174+07:00  INFO ... Started Ss04Hw02ApplicationTests in 6.531 seconds

Defensive mapper rejected invalid LLM output before persistence:
[driverName is required, vehiclePlate is required, description is required,
 incidentType is unsupported: không xác định, severity is unsupported: rất gấp,
 occurredAt must be ISO-8601 and include a UTC offset: 18/08/2026 12:30,
 confidence must be between 0 and 1]

Ss04Hw02ApplicationTests > mapperRejectsUntrustedInvalidExtractionBeforePersistence() PASSED

=== INCIDENT RUNTIME PROOF ===
BeanOutputConverter -> record = SUCCESS
DTO record instantiated: IncidentExtraction[driverName=Nguyễn Văn An, driverPhone=null,
 vehiclePlate=51c-123.45, incidentType=Va chạm,
 description=Xe va chạm nhẹ tại giao lộ, location=null,
 occurredAt=2026-08-18T12:30:00+07:00, severity=Trung bình, confidence=0.92]
IncidentExtraction.isRecord = true
JPA no-arg constructor modifier = protected
Entity persisted; generated id = 1
Nullable fields accepted; driverPhone = null, location = null
Mapped enum/time/confidence = COLLISION / 2026-08-18T05:30:00Z / 0.920
=== END INCIDENT RUNTIME PROOF ===

Ss04Hw02ApplicationTests > recordAndEntityCanBeCreatedAndPersisted() PASSED

BUILD SUCCESSFUL in 18s
5 actionable tasks: 5 executed
```

Các dòng trên đồng thời chứng minh:

1. `BeanOutputConverter` khởi tạo Java record thành công bằng canonical constructor, không cần no-arg constructor.
2. Hibernate nhận diện Entity và constructor JPA `protected`, khởi tạo persistence unit không có runtime error.
3. `@GeneratedValue` hoạt động: ID là `null` do application không gán và trở thành `1` sau persist/flush.
4. Các trường được thiết kế nullable (`driverPhone`, `location`) thực sự nhận `null` mà không gây lỗi database.
5. Chuỗi tiếng Việt được mapper chuẩn hóa sang enum, thời gian `+07:00` được đổi đúng sang UTC và confidence được lưu theo scale 3.
6. Output không hợp lệ bị từ chối với bảy lỗi cụ thể trước khi tạo/persist Entity.

## 5. Kết luận

Phương án DTO trung gian có thêm một lượng mã nhỏ nhưng tạo ra một **anti-corruption layer** cần thiết giữa đầu ra xác suất của LLM và dữ liệu lâu dài của CRM. Database constraints vẫn được giữ làm tuyến phòng thủ cuối, nhưng không bị dùng thay cho validation nghiệp vụ. Thiết kế này giảm coupling, không để AI chạm vào ID/audit fields, giữ Entity đóng gói và tạo thông báo lỗi có thể xử lý được. Vì vậy đây là lựa chọn an toàn và dễ bảo trì hơn cho production.
