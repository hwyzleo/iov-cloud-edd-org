package net.hwyz.iov.cloud.edd.org.service.infrastructure.persistence.mapper;

import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import net.hwyz.iov.cloud.edd.org.service.infrastructure.persistence.po.DealershipPo;

import javax.sql.DataSource;
import java.io.InputStream;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * EDD-ORG-DSN-CR-005：DealershipMapper 真实 MySQL 集成测试（临时 schema + Flyway V1~V5 + 真实 MyBatis XML）。
 * <p>
 * 连接信息通过系统属性 org.it.mysql.* 或环境变量 ORG_IT_MYSQL_* 提供；不可用时以跳过并说明原因结束。
 */
class DealershipMapperCr005IntegrationTest {

    private static final String HOST = propOrEnv("org.it.mysql.host", "ORG_IT_MYSQL_HOST", "127.0.0.1");
    private static final String PORT = propOrEnv("org.it.mysql.port", "ORG_IT_MYSQL_PORT", "3306");
    private static final String USER = propOrEnv("org.it.mysql.username", "ORG_IT_MYSQL_USERNAME", "root");
    private static final String PASSWORD = propOrEnv("org.it.mysql.password", "ORG_IT_MYSQL_PASSWORD", "");
    private static final String URL_PARAMS = "?useUnicode=true&characterEncoding=utf8&allowMultiQueries=true"
            + "&allowPublicKeyRetrieval=true&useSSL=false&connectionTimeZone=UTC"
            + "&forceConnectionTimeZoneToSession=true&preserveInstants=true";

    private static String schema;
    private static SqlSessionFactory sqlSessionFactory;

    private SqlSession session;
    private DealershipMapper mapper;

    private static String propOrEnv(String property, String env, String defaultValue) {
        String value = System.getProperty(property);
        if (value == null || value.isBlank()) {
            value = System.getenv(env);
        }
        return value == null || value.isBlank() ? defaultValue : value;
    }

    private static String serverUrl() {
        return "jdbc:mysql://" + HOST + ":" + PORT + "/" + URL_PARAMS;
    }

    private static String schemaUrl(String target) {
        return "jdbc:mysql://" + HOST + ":" + PORT + "/" + target + URL_PARAMS;
    }

    @BeforeAll
    static void initSchema() {
        try (Connection ignored = DriverManager.getConnection(serverUrl(), USER, PASSWORD)) {
            // 可连接
        } catch (SQLException e) {
            Assumptions.abort("MySQL 集成测试未执行：无法连接 " + serverUrl() + "（" + e.getMessage() + "）");
        }
        try {
            schema = "db_org_cr005_it_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
            try (Connection connection = DriverManager.getConnection(serverUrl(), USER, PASSWORD);
                 Statement statement = connection.createStatement()) {
                statement.execute("CREATE DATABASE `" + schema + "` DEFAULT CHARSET utf8mb4");
            }
            Flyway.configure()
                    .dataSource(schemaUrl(schema), USER, PASSWORD)
                    .locations("classpath:db/migration")
                    .encoding(java.nio.charset.StandardCharsets.UTF_8)
                    .baselineOnMigrate(true)
                    .load()
                    .migrate();
            DataSource dataSource = new UnpooledDataSource("com.mysql.cj.jdbc.Driver",
                    schemaUrl(schema), USER, PASSWORD);
            Environment environment = new Environment("org-it", new JdbcTransactionFactory(), dataSource);
            Configuration configuration = new Configuration(environment);
            configuration.setMapUnderscoreToCamelCase(true);
            try (InputStream inputStream = Resources.getResourceAsStream("mappers/DealershipMapper.xml")) {
                new XMLMapperBuilder(inputStream, configuration, "mappers/DealershipMapper.xml",
                        configuration.getSqlFragments()).parse();
            }
            sqlSessionFactory = new SqlSessionFactoryBuilder().build(configuration);
        } catch (Exception e) {
            dropSchema();
            throw new IllegalStateException("初始化门门店 MySQL 集成测试 schema 失败: " + e.getMessage(), e);
        }
    }

    @AfterAll
    static void cleanupSchema() {
        dropSchema();
    }

    private static void dropSchema() {
        if (schema == null) {
            return;
        }
        try (Connection connection = DriverManager.getConnection(serverUrl(), USER, PASSWORD);
             Statement statement = connection.createStatement()) {
            statement.execute("DROP DATABASE IF EXISTS `" + schema + "`");
        } catch (SQLException ignored) {
            // 清理失败不影响用例结论
        } finally {
            schema = null;
        }
    }

    @BeforeEach
    void openSession() throws SQLException {
        session = sqlSessionFactory.openSession(true);
        mapper = session.getMapper(DealershipMapper.class);
        try (Connection connection = DriverManager.getConnection(schemaUrl(schema), USER, PASSWORD);
             Statement statement = connection.createStatement()) {
            statement.execute("DELETE FROM tb_dealership");
        }
    }

    @AfterEach
    void closeSession() {
        if (session != null) {
            session.close();
        }
    }

    @Test
    @DisplayName("selectPoByMap：各筛选条件、FIND_IN_SET 服务类型、state/enable 与排序")
    void selectPoByMapFilters() {
        insert(po("SHDE01", "上海交付门店", "R1", "A1", "ORG1", "310000", "310100", "310105", "S,D", "1", true, 2));
        insert(po("SHSA01", "上海销售门店", "R1", "A2", "ORG2", "310000", "310100", "310101", "A", "5", false, 1));
        insert(po("NJSA01", "南京销售门店", "R2", "A3", "ORG2", "320000", "320100", "320102", "S,A", "0", true, 0));

        assertThat(mapper.selectPoByMap(map("code", "SHDE01")))
                .extracting(DealershipPo::getCode).containsExactly("SHDE01");
        assertThat(mapper.selectPoByMap(map("name", "%交付%")))
                .extracting(DealershipPo::getCode).containsExactly("SHDE01");
        assertThat(mapper.selectPoByMap(map("regionCode", "R1")))
                .extracting(DealershipPo::getCode).containsExactly("SHSA01", "SHDE01");
        assertThat(mapper.selectPoByMap(map("areaCode", "A3")))
                .extracting(DealershipPo::getCode).containsExactly("NJSA01");
        assertThat(mapper.selectPoByMap(map("orgCode", "ORG2")))
                .extracting(DealershipPo::getCode).containsExactly("NJSA01", "SHSA01");
        assertThat(mapper.selectPoByMap(map("provinceCode", "310000")))
                .extracting(DealershipPo::getCode).containsExactly("SHSA01", "SHDE01");
        assertThat(mapper.selectPoByMap(map("cityCode", "320100")))
                .extracting(DealershipPo::getCode).containsExactly("NJSA01");
        assertThat(mapper.selectPoByMap(map("countyCode", "310105")))
                .extracting(DealershipPo::getCode).containsExactly("SHDE01");
        // FIND_IN_SET
        assertThat(mapper.selectPoByMap(map("serviceType", "S")))
                .extracting(DealershipPo::getCode).containsExactly("NJSA01", "SHDE01");
        assertThat(mapper.selectPoByMap(map("serviceType", "D")))
                .extracting(DealershipPo::getCode).containsExactly("SHDE01");
        assertThat(mapper.selectPoByMap(map("serviceType", "A")))
                .extracting(DealershipPo::getCode).containsExactly("NJSA01", "SHSA01");
        assertThat(mapper.selectPoByMap(map("state", "5")))
                .extracting(DealershipPo::getCode).containsExactly("SHSA01");
        assertThat(mapper.selectPoByMap(map("enable", false)))
                .extracting(DealershipPo::getCode).containsExactly("SHSA01");
        Map<String, Object> combo = map("serviceType", "S");
        combo.put("state", "0");
        combo.put("enable", true);
        assertThat(mapper.selectPoByMap(combo))
                .extracting(DealershipPo::getCode).containsExactly("NJSA01");
        // 排序 sort ASC, id DESC
        assertThat(mapper.selectPoByMap(new HashMap<>()))
                .extracting(DealershipPo::getCode).containsExactly("NJSA01", "SHSA01", "SHDE01");
    }

    @Test
    @DisplayName("updatePo：清空可选字段、必填覆盖、不覆盖 code、审计/版本递增")
    void updatePoClearsOptionalFieldsAndKeepsCode() throws Exception {
        DealershipPo original = po("SHDE01", "上海交付门店", "R1", "A1", "ORG1", "310000", "310100", "310105",
                "S,D", "1", true, 2);
        original.setShortName("简称");
        original.setEngName("Eng");
        original.setFormerName("曾用名");
        original.setStoreFormat((short) 1);
        original.setRegisteredCapital(new BigDecimal("1000.00"));
        original.setShowroomArea("500");
        original.setGroundArea("2000");
        original.setBusinessScope("范围");
        original.setBusinessHours("09:00-18:00");
        original.setAddress("地址");
        original.setLon("121.47");
        original.setLat("31.23");
        original.setProvinceCode("310000");
        original.setCityCode("310100");
        original.setCountyCode("310105");
        original.setFax("021-1");
        original.setTel("021-2");
        original.setMobile("13800000000");
        original.setZipcode("200000");
        original.setEmail("a@example.com");
        original.setServiceTel("400-1");
        original.setLegalPerson("张三");
        original.setManager("李四");
        original.setDescription("备注");
        original.setCreateBy("7");
        insert(original);

        DealershipPo update = new DealershipPo();
        update.setId(original.getId());
        update.setCode("CHANGED");
        update.setName("新门店名称");
        update.setRegionCode("R9");
        update.setAreaCode("A9");
        update.setOrgCode("ORG9");
        update.setServiceType("A");
        update.setState("5");
        update.setEnable(false);
        update.setSort(9);
        update.setModifyBy("8");
        assertThat(mapper.updatePo(update)).isEqualTo(1);

        DealershipPo after = mapper.selectPoById(original.getId());
        assertThat(after.getCode()).isEqualTo("SHDE01");
        assertThat(after.getName()).isEqualTo("新门店名称");
        assertThat(after.getRegionCode()).isEqualTo("R9");
        assertThat(after.getAreaCode()).isEqualTo("A9");
        assertThat(after.getOrgCode()).isEqualTo("ORG9");
        assertThat(after.getServiceType()).isEqualTo("A");
        assertThat(after.getState()).isEqualTo("5");
        assertThat(after.getEnable()).isFalse();
        assertThat(after.getSort()).isEqualTo(9);
        assertThat(after.getShortName()).isNull();
        assertThat(after.getEngName()).isNull();
        assertThat(after.getFormerName()).isNull();
        assertThat(after.getStoreFormat()).isNull();
        assertThat(after.getRegisteredCapital()).isNull();
        assertThat(after.getShowroomArea()).isNull();
        assertThat(after.getGroundArea()).isNull();
        assertThat(after.getBusinessScope()).isNull();
        assertThat(after.getBusinessHours()).isNull();
        assertThat(after.getAddress()).isNull();
        assertThat(after.getLon()).isNull();
        assertThat(after.getLat()).isNull();
        assertThat(after.getProvinceCode()).isNull();
        assertThat(after.getCityCode()).isNull();
        assertThat(after.getCountyCode()).isNull();
        assertThat(after.getFax()).isNull();
        assertThat(after.getTel()).isNull();
        assertThat(after.getMobile()).isNull();
        assertThat(after.getZipcode()).isNull();
        assertThat(after.getEmail()).isNull();
        assertThat(after.getServiceTel()).isNull();
        assertThat(after.getLegalPerson()).isNull();
        assertThat(after.getManager()).isNull();
        assertThat(after.getDescription()).isNull();
        assertThat(after.getCreateBy()).isEqualTo("7");
        assertThat(after.getModifyBy()).isEqualTo("8");
        assertThat(after.getRowVersion()).isEqualTo(2);
    }

    @Test
    @DisplayName("batchLogicalDeletePo：批量逻辑删除幂等；唯一校验包含失效记录；selectPoByCodes 仅返回有效记录")
    void logicalDeleteAndUniqueIncludingInvalid() throws Exception {
        DealershipPo a = po("DEL01", "待删除门店A", "R1", "A1", "ORG1", "310000", "310100", "310105",
                "S", "1", true, 1);
        DealershipPo b = po("DEL02", "待删除门店B", "R1", "A1", "ORG1", "310000", "310100", "310105",
                "S", "1", true, 2);
        DealershipPo c = po("KEEP01", "保留门店", "R1", "A1", "ORG1", "310000", "310100", "310105",
                "S", "1", true, 0);
        insert(a);
        insert(b);
        insert(c);
        assertThat(mapper.selectPoByCode("DEL01")).isNotNull();
        assertThat(mapper.countByCodeIncludingInvalid("DEL01", null)).isEqualTo(1);
        assertThat(mapper.countByCodeIncludingInvalid("DEL01", a.getId())).isZero();

        Long[] ids = {a.getId(), b.getId(), a.getId()};
        assertThat(mapper.batchLogicalDeletePo(ids)).isEqualTo(2);
        assertThat(mapper.batchLogicalDeletePo(ids)).isZero();

        assertThat(mapper.selectPoById(a.getId())).isNull();
        assertThat(mapper.selectPoByCode("DEL01")).isNull();
        assertThat(mapper.countByCodeIncludingInvalid("DEL01", null)).isEqualTo(1);
        assertThat(mapper.countByCodeIncludingInvalid("DEL01", a.getId())).isZero();
        assertThat(mapper.countByCodeIncludingInvalid("NEW01", null)).isZero();
        // 仅返回有效记录
        assertThat(mapper.selectPoByCodes(List.of("DEL01", "DEL02", "KEEP01", "MISSING")))
                .extracting(DealershipPo::getCode).containsExactly("KEEP01");
        // 数据库仍保留墓碑记录，row_valid=0、row_version+1
        try (Connection connection = DriverManager.getConnection(schemaUrl(schema), USER, PASSWORD);
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT row_valid, row_version, code FROM tb_dealership WHERE id = ?")) {
            statement.setLong(1, a.getId());
            try (ResultSet rs = statement.executeQuery()) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt("row_valid")).isZero();
                assertThat(rs.getInt("row_version")).isEqualTo(2);
                assertThat(rs.getString("code")).isEqualTo("DEL01");
            }
        }
    }

    @Test
    @DisplayName("selectPoByCodes 排序 sort ASC,id DESC；batchInsertPo 批量插入可复用")
    void selectByCodesOrderingAndBatchInsert() {
        List<DealershipPo> batch = new ArrayList<>();
        batch.add(po("B1", "批量1", "R1", "A1", "ORG1", "310000", "310100", "310105", "S", "1", true, 2));
        batch.add(po("B2", "批量2", "R1", "A1", "ORG1", "310000", "310100", "310105", "D", "1", true, 2));
        batch.add(po("B3", "批量3", "R1", "A1", "ORG1", "310000", "310100", "310105", "A", "1", true, 1));
        assertThat(mapper.batchInsertPo(batch)).isEqualTo(3);
        assertThat(mapper.selectPoByCodes(List.of("B1", "B2", "B3")))
                .extracting(DealershipPo::getCode).containsExactly("B3", "B2", "B1");
    }

    private void insert(DealershipPo po) {
        assertThat(mapper.insertPo(po)).isEqualTo(1);
        assertThat(po.getId()).isNotNull();
    }

    private Map<String, Object> map(String key, Object value) {
        Map<String, Object> map = new HashMap<>();
        map.put(key, value);
        return map;
    }

    private DealershipPo po(String code, String name, String region, String area, String org,
                             String province, String city, String county, String serviceType,
                             String state, boolean enable, int sort) {
        return DealershipPo.builder()
                .code(code).name(name).regionCode(region).areaCode(area).orgCode(org)
                .provinceCode(province).cityCode(city).countyCode(county)
                .serviceType(serviceType).state(state).enable(enable).sort(sort)
                .rowValid(true).build();
    }
}
