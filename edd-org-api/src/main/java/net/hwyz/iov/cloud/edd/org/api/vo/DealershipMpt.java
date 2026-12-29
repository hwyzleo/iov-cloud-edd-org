package net.hwyz.iov.cloud.edd.org.api.vo;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.*;
import net.hwyz.iov.cloud.framework.common.annotation.Excel;
import net.hwyz.iov.cloud.framework.common.bean.BaseRequest;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 管理后台销售门店
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class DealershipMpt extends BaseRequest {

    /**
     * 门店ID
     */
    private Long id;

    /**
     * 门店代码
     */
    @NotBlank(message = "门店代码不能为空")
    @Size(max = 50, message = "门店代码长度不能超过50")
    @Pattern(regexp = "^\\s*[A-Za-z0-9_-]{1,50}\\s*$", message = "门店代码只能包含字母、数字、下划线和连字符")
    @Excel(name = "门店代码", sort = 1, prompt = "必填，字母/数字/下划线/连字符，最长50")
    private String code;

    /**
     * 门店全称
     */
    @NotBlank(message = "门店名称不能为空")
    @Size(max = 255, message = "门店名称长度不能超过255")
    @Excel(name = "门店名称", sort = 2, prompt = "必填，最长255")
    private String name;

    /**
     * 简称
     */
    @Size(max = 255, message = "简称长度不能超过255")
    @Excel(name = "简称", sort = 3)
    private String shortName;

    /**
     * 英文名称
     */
    @Size(max = 255, message = "英文名称长度不能超过255")
    @Excel(name = "英文名称", sort = 4)
    private String engName;

    /**
     * 曾用名称
     */
    @Size(max = 255, message = "曾用名称长度不能超过255")
    @Excel(name = "曾用名称", sort = 5)
    private String formerName;

    /**
     * 经营类型：1-直营，2-授权，3-经销
     */
    @Min(value = 1, message = "经营类型仅支持1-直营/2-授权/3-经销")
    @Max(value = 3, message = "经营类型仅支持1-直营/2-授权/3-经销")
    @Excel(name = "经营类型", sort = 6, prompt = "可空，1-直营，2-授权，3-经销", combo = {"1", "2", "3"})
    private Short storeFormat;

    /**
     * 服务类型：S-销售，D-交付，A-售后
     */
    @NotBlank(message = "服务类型不能为空")
    @Excel(name = "服务类型", sort = 7, prompt = "必填，S-销售/D-交付/A-售后，多选英文逗号分隔（如 S,D）")
    private String serviceType;

    /**
     * 注册资金
     */
    @DecimalMin(value = "0", message = "注册资金不能小于0")
    @Digits(integer = 10, fraction = 2, message = "注册资金最多10位整数和2位小数")
    @Excel(name = "注册资金", sort = 8, prompt = "可空，≥0，最多10位整数2位小数")
    private BigDecimal registeredCapital;

    /**
     * 展厅面积
     */
    @Size(max = 255, message = "展厅面积长度不能超过255")
    @Excel(name = "展厅面积", sort = 9)
    private String showroomArea;

    /**
     * 占地面积
     */
    @Size(max = 255, message = "占地面积长度不能超过255")
    @Excel(name = "占地面积", sort = 10)
    private String groundArea;

    /**
     * 经营范围
     */
    @Size(max = 255, message = "经营范围长度不能超过255")
    @Excel(name = "经营范围", sort = 11)
    private String businessScope;

    /**
     * 营业时间
     */
    @Size(max = 255, message = "营业时间长度不能超过255")
    @Excel(name = "营业时间", sort = 12, prompt = "可空，HH:mm-HH:mm，多时段英文逗号分隔，支持跨日（如 22:00-02:00）")
    private String businessHours;

    /**
     * 门店地址
     */
    @Size(max = 255, message = "门店地址长度不能超过255")
    @Excel(name = "门店地址", sort = 13)
    private String address;

    /**
     * 地址经度
     */
    @Size(max = 50, message = "经度长度不能超过50")
    @Excel(name = "经度", sort = 14, prompt = "可空，与纬度成对填写，WGS84十进制度 -180~180")
    private String lon;

    /**
     * 地址纬度
     */
    @Size(max = 50, message = "纬度长度不能超过50")
    @Excel(name = "纬度", sort = 15, prompt = "可空，与经度成对填写，WGS84十进制度 -90~90")
    private String lat;

    /**
     * 大区代码
     */
    @NotBlank(message = "大区代码不能为空")
    @Size(max = 50, message = "大区代码长度不能超过50")
    @Excel(name = "大区代码", sort = 16, prompt = "必填，最长50")
    private String regionCode;

    /**
     * 小区代码
     */
    @NotBlank(message = "小区代码不能为空")
    @Size(max = 50, message = "小区代码长度不能超过50")
    @Excel(name = "小区代码", sort = 17, prompt = "必填，最长50")
    private String areaCode;

    /**
     * 组织代码
     */
    @NotBlank(message = "组织代码不能为空")
    @Size(max = 50, message = "组织代码长度不能超过50")
    @Excel(name = "组织代码", sort = 18, prompt = "必填，最长50，来源组织树")
    private String orgCode;

    /**
     * 省级行政区代码
     */
    @Size(max = 20, message = "省级行政区代码长度不能超过20")
    @Excel(name = "省级行政区代码", sort = 19, prompt = "可空，最长20")
    private String provinceCode;

    /**
     * 地区级行政区代码
     */
    @Size(max = 20, message = "地区级行政区代码长度不能超过20")
    @Excel(name = "地区级行政区代码", sort = 20, prompt = "可空，最长20")
    private String cityCode;

    /**
     * 县级行政区代码
     */
    @Size(max = 20, message = "县级行政区代码长度不能超过20")
    @Excel(name = "县级行政区代码", sort = 21, prompt = "可空，最长20")
    private String countyCode;

    /**
     * 传真
     */
    @Size(max = 50, message = "传真长度不能超过50")
    @Excel(name = "传真", sort = 22)
    private String fax;

    /**
     * 电话
     */
    @Size(max = 50, message = "电话长度不能超过50")
    @Excel(name = "电话", sort = 23)
    private String tel;

    /**
     * 手机
     */
    @Size(max = 50, message = "手机长度不能超过50")
    @Excel(name = "手机", sort = 24)
    private String mobile;

    /**
     * 邮编
     */
    @Size(max = 50, message = "邮编长度不能超过50")
    @Pattern(regexp = "^\\s*(\\d{6})?\\s*$", message = "邮政编码应为6位数字")
    @Excel(name = "邮编", sort = 25, prompt = "可空，6位数字")
    private String zipcode;

    /**
     * 电子邮箱
     */
    @Size(max = 255, message = "电子邮箱长度不能超过255")
    @Email(message = "电子邮箱格式不正确")
    @Excel(name = "电子邮箱", sort = 26, prompt = "可空，标准邮箱格式")
    private String email;

    /**
     * 服务电话
     */
    @Size(max = 255, message = "服务电话长度不能超过255")
    @Excel(name = "服务电话", sort = 27)
    private String serviceTel;

    /**
     * 法人
     */
    @Size(max = 255, message = "法人长度不能超过255")
    @Excel(name = "法人", sort = 28)
    private String legalPerson;

    /**
     * 店长
     */
    @Size(max = 255, message = "店长长度不能超过255")
    @Excel(name = "店长", sort = 29)
    private String manager;

    /**
     * 门店状态：0-停业，1-营业，2-在建，3-取消，4-整改，5-撤销
     */
    @NotBlank(message = "门店状态不能为空")
    @Pattern(regexp = "^\\s*[0-5]\\s*$", message = "门店状态必须为0-5")
    @Excel(name = "门店状态", sort = 30, prompt = "必填，0-停业/1-营业/2-在建/3-取消/4-整改/5-撤销",
            combo = {"0", "1", "2", "3", "4", "5"})
    private String state;

    /**
     * 是否启用
     */
    @Excel(name = "是否启用", sort = 31, prompt = "true/false，缺省 true", combo = {"true", "false"})
    private Boolean enable;

    /**
     * 排序
     */
    @Excel(name = "排序", sort = 32, prompt = "可空，缺省 0")
    private Integer sort;

    /**
     * 备注
     */
    @Size(max = 255, message = "备注长度不能超过255")
    @Excel(name = "备注", sort = 33)
    private String description;

    /**
     * 创建时间
     */
    @Excel(name = "创建时间", sort = 34, dateFormat = "yyyy-MM-dd HH:mm:ss", width = 20, prompt = "系统生成，只读；导入忽略")
    private Date createTime;

    /**
     * 修改时间（只读，不导出/不导入）
     */
    private Date modifyTime;

}
