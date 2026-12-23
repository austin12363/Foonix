#pragma once

#include <cctype>
#include <cmath>
#include <cstdint>
#include <cstdlib>
#include <iomanip>
#include <map>
#include <sstream>
#include <string>
#include <variant>
#include <vector>

namespace foonix::json {

struct Value {
    using Object = std::map<std::string, Value>;
    using Array = std::vector<Value>;
    using Storage = std::variant<std::nullptr_t, bool, double, std::string, Array, Object>;

    Storage data = nullptr;

    Value() = default;
    Value(std::nullptr_t) : data(nullptr) {}
    Value(bool b) : data(b) {}
    Value(int i) : data(static_cast<double>(i)) {}
    Value(int64_t i) : data(static_cast<double>(i)) {}
    Value(double d) : data(d) {}
    Value(const char* s) : data(std::string(s)) {}
    Value(std::string s) : data(std::move(s)) {}
    Value(Array a) : data(std::move(a)) {}
    Value(Object o) : data(std::move(o)) {}

    [[nodiscard]] bool isNull() const { return std::holds_alternative<std::nullptr_t>(data); }
    [[nodiscard]] bool isBool() const { return std::holds_alternative<bool>(data); }
    [[nodiscard]] bool isNumber() const { return std::holds_alternative<double>(data); }
    [[nodiscard]] bool isString() const { return std::holds_alternative<std::string>(data); }
    [[nodiscard]] bool isArray() const { return std::holds_alternative<Array>(data); }
    [[nodiscard]] bool isObject() const { return std::holds_alternative<Object>(data); }

    [[nodiscard]] bool asBool(bool def = false) const {
        return isBool() ? std::get<bool>(data) : def;
    }
    [[nodiscard]] double asDouble(double def = 0.0) const {
        if (isNumber()) return std::get<double>(data);
        if (isString()) {
            const auto& s = std::get<std::string>(data);
            char* end = nullptr;
            const double v = std::strtod(s.c_str(), &end);
            return (end != s.c_str()) ? v : def;
        }
        return def;
    }
    [[nodiscard]] float asFloat(float def = 0.0f) const { return static_cast<float>(asDouble(def)); }
    [[nodiscard]] int64_t asInt64(int64_t def = 0) const { return static_cast<int64_t>(std::llround(asDouble(static_cast<double>(def)))); }
    [[nodiscard]] int32_t asInt(int32_t def = 0) const { return static_cast<int32_t>(asInt64(def)); }
    [[nodiscard]] std::string asString(const std::string& def = "") const {
        if (isString()) return std::get<std::string>(data);
        return def;
    }
    [[nodiscard]] const Array& asArray() const {
        static const Array kEmpty;
        return isArray() ? std::get<Array>(data) : kEmpty;
    }
    [[nodiscard]] const Object& asObject() const {
        static const Object kEmpty;
        return isObject() ? std::get<Object>(data) : kEmpty;
    }

    [[nodiscard]] const Value* find(const std::string& key) const {
        if (!isObject()) return nullptr;
        const auto& obj = std::get<Object>(data);
        auto it = obj.find(key);
        return (it != obj.end()) ? &it->second : nullptr;
    }

    [[nodiscard]] std::string getString(const std::string& key, const std::string& def = "") const {
        const auto* v = find(key);
        return v ? v->asString(def) : def;
    }
    [[nodiscard]] double getDouble(const std::string& key, double def = 0.0) const {
        const auto* v = find(key);
        return v ? v->asDouble(def) : def;
    }
    [[nodiscard]] float getFloat(const std::string& key, float def = 0.0f) const {
        return static_cast<float>(getDouble(key, def));
    }
    [[nodiscard]] int32_t getInt(const std::string& key, int32_t def = 0) const {
        const auto* v = find(key);
        return v ? v->asInt(def) : def;
    }
    [[nodiscard]] int64_t getInt64(const std::string& key, int64_t def = 0) const {
        const auto* v = find(key);
        return v ? v->asInt64(def) : def;
    }
    [[nodiscard]] bool getBool(const std::string& key, bool def = false) const {
        const auto* v = find(key);
        return v ? v->asBool(def) : def;
    }
};

inline std::string escapeString(const std::string& s) {
    std::ostringstream out;
    out << '"';
    for (unsigned char c : s) {
        switch (c) {
            case '"':  out << "\\\""; break;
            case '\\': out << "\\\\"; break;
            case '\b': out << "\\b"; break;
            case '\f': out << "\\f"; break;
            case '\n': out << "\\n"; break;
            case '\r': out << "\\r"; break;
            case '\t': out << "\\t"; break;
            default:
                if (c < 0x20) {
                    out << "\\u" << std::hex << std::setw(4) << std::setfill('0') << static_cast<int>(c) << std::dec;
                } else {
                    out << static_cast<char>(c);
                }
        }
    }
    out << '"';
    return out.str();
}

inline std::string stringify(const Value& v) {
    std::ostringstream out;
    if (v.isNull()) {
        out << "null";
    } else if (v.isBool()) {
        out << (v.asBool() ? "true" : "false");
    } else if (v.isNumber()) {
        const double d = v.asDouble();
        if (!std::isfinite(d)) {
            out << "0";
        } else if (std::floor(d) == d && std::fabs(d) < 1e15) {
            out << static_cast<int64_t>(d);
        } else {
            out << std::setprecision(9) << d;
        }
    } else if (v.isString()) {
        out << escapeString(v.asString());
    } else if (v.isArray()) {
        out << '[';
        const auto& arr = v.asArray();
        for (size_t i = 0; i < arr.size(); ++i) {
            if (i > 0) out << ',';
            out << stringify(arr[i]);
        }
        out << ']';
    } else if (v.isObject()) {
        out << '{';
        const auto& obj = v.asObject();
        size_t i = 0;
        for (const auto& [k, val] : obj) {
            if (i++ > 0) out << ',';
            out << escapeString(k) << ':' << stringify(val);
        }
        out << '}';
    }
    return out.str();
}

class Parser {
public:
    explicit Parser(const std::string& input) : s_(input) {}

    bool parse(Value& out) {
        skipWs();
        if (!parseValue(out)) return false;
        skipWs();
        return pos_ == s_.size();
    }

private:
    void skipWs() {
        while (pos_ < s_.size() && std::isspace(static_cast<unsigned char>(s_[pos_]))) ++pos_;
    }

    bool parseValue(Value& out) {
        skipWs();
        if (pos_ >= s_.size()) return false;
        const char c = s_[pos_];
        if (c == '{') return parseObject(out);
        if (c == '[') return parseArray(out);
        if (c == '"') {
            std::string str;
            if (!parseString(str)) return false;
            out = Value(std::move(str));
            return true;
        }
        if (c == 't' && s_.compare(pos_, 4, "true") == 0) { pos_ += 4; out = Value(true); return true; }
        if (c == 'f' && s_.compare(pos_, 5, "false") == 0) { pos_ += 5; out = Value(false); return true; }
        if (c == 'n' && s_.compare(pos_, 4, "null") == 0) { pos_ += 4; out = Value(nullptr); return true; }
        if (c == '-' || std::isdigit(static_cast<unsigned char>(c))) return parseNumber(out);
        return false;
    }

    static void appendUtf8(std::string& dst, uint32_t cp) {
        if (cp <= 0x7F) {
            dst.push_back(static_cast<char>(cp));
        } else if (cp <= 0x7FF) {
            dst.push_back(static_cast<char>(0xC0 | ((cp >> 6) & 0x1F)));
            dst.push_back(static_cast<char>(0x80 | (cp & 0x3F)));
        } else if (cp <= 0xFFFF) {
            dst.push_back(static_cast<char>(0xE0 | ((cp >> 12) & 0x0F)));
            dst.push_back(static_cast<char>(0x80 | ((cp >> 6) & 0x3F)));
            dst.push_back(static_cast<char>(0x80 | (cp & 0x3F)));
        } else {
            dst.push_back(static_cast<char>(0xF0 | ((cp >> 18) & 0x07)));
            dst.push_back(static_cast<char>(0x80 | ((cp >> 12) & 0x3F)));
            dst.push_back(static_cast<char>(0x80 | ((cp >> 6) & 0x3F)));
            dst.push_back(static_cast<char>(0x80 | (cp & 0x3F)));
        }
    }

    bool parseHex4(uint32_t& out) {
        if (pos_ + 4 > s_.size()) return false;
        out = 0;
        for (int i = 0; i < 4; ++i) {
            const char h = s_[pos_++];
            out <<= 4;
            if (h >= '0' && h <= '9') out |= static_cast<uint32_t>(h - '0');
            else if (h >= 'a' && h <= 'f') out |= static_cast<uint32_t>(h - 'a' + 10);
            else if (h >= 'A' && h <= 'F') out |= static_cast<uint32_t>(h - 'A' + 10);
            else return false;
        }
        return true;
    }

    bool parseString(std::string& out) {
        if (pos_ >= s_.size() || s_[pos_] != '"') return false;
        ++pos_;
        out.clear();
        while (pos_ < s_.size()) {
            const char c = s_[pos_++];
            if (c == '"') return true;
            if (c == '\\') {
                if (pos_ >= s_.size()) return false;
                const char esc = s_[pos_++];
                switch (esc) {
                    case '"':  out.push_back('"'); break;
                    case '\\': out.push_back('\\'); break;
                    case '/':  out.push_back('/'); break;
                    case 'b':  out.push_back('\b'); break;
                    case 'f':  out.push_back('\f'); break;
                    case 'n':  out.push_back('\n'); break;
                    case 'r':  out.push_back('\r'); break;
                    case 't':  out.push_back('\t'); break;
                    case 'u': {
                        uint32_t cp = 0;
                        if (!parseHex4(cp)) return false;
                        if (cp >= 0xD800 && cp <= 0xDBFF && pos_ + 2 <= s_.size() && s_[pos_] == '\\' && s_[pos_ + 1] == 'u') {
                            pos_ += 2;
                            uint32_t low = 0;
                            if (parseHex4(low) && low >= 0xDC00 && low <= 0xDFFF) {
                                cp = 0x10000 + (((cp - 0xD800) << 10) | (low - 0xDC00));
                            }
                        }
                        appendUtf8(out, cp);
                        break;
                    }
                    default: return false;
                }
            } else {
                out.push_back(c);
            }
        }
        return false;
    }

    bool parseNumber(Value& out) {
        const char* start = s_.c_str() + pos_;
        char* end = nullptr;
        const double d = std::strtod(start, &end);
        if (end == start) return false;
        pos_ = static_cast<size_t>(end - s_.c_str());
        out = Value(d);
        return true;
    }

    bool parseArray(Value& out) {
        ++pos_; // skip '['
        Value::Array arr;
        skipWs();
        if (pos_ < s_.size() && s_[pos_] == ']') { ++pos_; out = Value(std::move(arr)); return true; }
        while (pos_ < s_.size()) {
            Value elem;
            if (!parseValue(elem)) return false;
            arr.push_back(std::move(elem));
            skipWs();
            if (pos_ >= s_.size()) return false;
            if (s_[pos_] == ',') { ++pos_; continue; }
            if (s_[pos_] == ']') { ++pos_; out = Value(std::move(arr)); return true; }
            return false;
        }
        return false;
    }

    bool parseObject(Value& out) {
        ++pos_; // skip '{'
        Value::Object obj;
        skipWs();
        if (pos_ < s_.size() && s_[pos_] == '}') { ++pos_; out = Value(std::move(obj)); return true; }
        while (pos_ < s_.size()) {
            skipWs();
            std::string key;
            if (!parseString(key)) return false;
            skipWs();
            if (pos_ >= s_.size() || s_[pos_] != ':') return false;
            ++pos_;
            Value val;
            if (!parseValue(val)) return false;
            obj[std::move(key)] = std::move(val);
            skipWs();
            if (pos_ >= s_.size()) return false;
            if (s_[pos_] == ',') { ++pos_; continue; }
            if (s_[pos_] == '}') { ++pos_; out = Value(std::move(obj)); return true; }
            return false;
        }
        return false;
    }

    const std::string& s_;
    size_t pos_ = 0;
};

inline bool parse(const std::string& text, Value& out) {
    Parser p(text);
    return p.parse(out);
}

} // namespace foonix::json
