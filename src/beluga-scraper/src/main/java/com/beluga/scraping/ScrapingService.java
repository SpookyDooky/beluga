package com.beluga.scraping;

import com.beluga.execution.model.task.ScrapingConfiguration;
import com.beluga.execution.model.task.extraction_configuration.ExtractionConfiguration;
import com.beluga.execution.model.task.extraction_configuration.attribute.AttributeExtractionConfiguration;
import com.beluga.execution.model.task.extraction_configuration.description_list.DescriptionListExtractionConfiguration;
import com.beluga.execution.model.task.extraction_configuration.description_list.DescriptionListExtractionDataPointConfiguration;
import com.beluga.execution.model.task.extraction_configuration.html.HtmlExtractionConfiguration;
import com.beluga.execution.model.task.extraction_configuration.image.ImageExtractionConfiguration;
import com.beluga.execution.model.task.extraction_configuration.json.JsonExtractionConfiguration;
import com.beluga.execution.model.task.extraction_configuration.text.TextExtractionConfiguration;
import com.beluga.http.model.HttpResult;
import com.beluga.http.service.HttpService;
import com.beluga.logging.ContextLogger;
import com.beluga.scraping.model.ScrapingResult;
import com.jayway.jsonpath.Configuration;
import com.jayway.jsonpath.InvalidJsonException;
import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.PathNotFoundException;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URL;
import java.nio.charset.Charset;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import static java.nio.charset.StandardCharsets.UTF_8;

@Service
public class ScrapingService {

    private static final Pattern XML_CONTENT_TYPE = Pattern.compile("(application|text)/\\w*\\+?xml.*", Pattern.CASE_INSENSITIVE);
    private static final Pattern JSON_CONTENT_TYPE = Pattern.compile("application/([\\w.-]+\\+)?json(\\s*;.*)?", Pattern.CASE_INSENSITIVE);

    private static final String ALL_ELEMENTS = "[*]";

    private final ContextLogger logger;
    private final HttpService httpService;
    private final Configuration jsonPathConfiguration;

    public ScrapingService(final ContextLogger logger,
                           final HttpService httpService,
                           final Configuration jsonPathConfiguration) {
        this.logger = logger;
        this.httpService = httpService;
        this.jsonPathConfiguration = jsonPathConfiguration;
    }

    public ScrapingResult scrape(final URL url,
                                 final ScrapingConfiguration scrapingProperties) {
        final HttpResult httpResult = httpService.get(url)
                .orElseThrow(() -> new IllegalStateException("Failed to retrieve page " + url.toString() + "."));

        return switch (scrapingProperties.getFormat()) {
            case HTML -> scrapeHtml(url, httpResult, scrapingProperties);
            case JSON -> scrapeJson(url, httpResult, scrapingProperties);
        };
    }

    private ScrapingResult scrapeHtml(final URL url,
                                      final HttpResult httpResult,
                                      final ScrapingConfiguration scrapingProperties) {
        validateIsScrapable(url, httpResult);
        final Document document = parse(httpResult);

        final List<Element> elements = selectElements(document, scrapingProperties.getItemSelector());
        logger.debug("Found " + elements.size() + " in document");

        final List<Map<String, Object>> result = elements.stream()
                .map(element -> extractData(element, scrapingProperties.getExtractionConfigurations()))
                .toList();

        return new ScrapingResult(
                document.toString(),
                result
        );
    }

    /**
     * The accepted content types are the same as jsoup accepts when it fetches a page itself: text, XML, or no content type at all.
     *
     * @param url        the url of the page.
     * @param httpResult the response for the page.
     * @throws IllegalStateException when the content type is not supported.
     */
    private void validateIsScrapable(final URL url,
                                     final HttpResult httpResult) {
        final String contentType = httpResult.getContentType();
        if (contentType != null && !isParsableContentType(contentType)) {
            throw new IllegalStateException("Failed to retrieve page " + url + ": unsupported content type " + contentType + ".");
        }
    }

    private boolean isParsableContentType(final String contentType) {
        return contentType.toLowerCase(Locale.ROOT).startsWith("text/")
                || XML_CONTENT_TYPE.matcher(contentType).matches();
    }

    private Document parse(final HttpResult httpResult) {
        try {
            return Jsoup.parse(
                    new ByteArrayInputStream(httpResult.getBody()),
                    httpResult.getCharset(),
                    httpResult.getUri().toString()
            );
        } catch (final IOException e) {
            throw new IllegalStateException("Failed to parse page " + httpResult.getUri() + ".", e);
        }
    }

    private List<Element> selectElements(final Document document,
                                         final String elementSelector) {
        return document.body()
                .select(elementSelector);
    }

    private Map<String, Object> extractData(final Element element,
                                            final List<ExtractionConfiguration> dataPointConfigurations) {
        final Map<String, Object> result = new HashMap<>();

        for (final ExtractionConfiguration dataPointConfiguration : dataPointConfigurations) {
            final Map<String, Object> dataPointResult = extractData(element, dataPointConfiguration);

            if (dataPointResult != null) {
                result.putAll(dataPointResult);
            }
        }
        return result;
    }

    private Map<String, Object> extractData(final Element element,
                                            final ExtractionConfiguration extractionConfiguration) {
        return switch (extractionConfiguration) {
            case AttributeExtractionConfiguration attributeExtractionConfiguration ->
                    extractData(element, attributeExtractionConfiguration);
            case DescriptionListExtractionConfiguration descriptionListExtractionConfiguration ->
                    extractData(element, descriptionListExtractionConfiguration);
            case HtmlExtractionConfiguration htmlExtractionConfiguration ->
                    extractData(element, htmlExtractionConfiguration);
            case ImageExtractionConfiguration imageExtractionConfiguration ->
                    extractData(element, imageExtractionConfiguration);
            case TextExtractionConfiguration textExtractionConfiguration ->
                    extractData(element, textExtractionConfiguration);
            default -> throw new IllegalArgumentException("Unsupported extraction configuration");
        };
    }

    private Map<String, Object> extractData(final Element element,
                                            final AttributeExtractionConfiguration extractionConfiguration) {
        final Elements selectedElements = element.select(extractionConfiguration.getSelector());

        return Map.of(
                extractionConfiguration.getField(),
                selectedElements.attr(extractionConfiguration.getAttribute())
        );
    }

    /**
     * Extracts the selected element as raw HTML.
     *
     * @param element                 the elements to extract the data from.
     * @param extractionConfiguration the configuration containing information about the values to extract data for.
     * @return the raw HTML stored under its configured field.
     */
    private Map<String, Object> extractData(final Element element,
                                            final HtmlExtractionConfiguration extractionConfiguration) {
        final Elements selectedElements = element.select(extractionConfiguration.getSelector());
        return Map.of(
                extractionConfiguration.getField(),
                selectedElements.html()
        );
    }

    /**
     * Extracts data from a description list for matching dt values.
     *
     * @param element                 the elements to extract the data from.
     * @param extractionConfiguration the configuration containing information about the values to extract data for.
     * @return the extracted data from the description list.
     */
    private Map<String, Object> extractData(final Element element,
                                            final DescriptionListExtractionConfiguration extractionConfiguration) {
        final Elements selectedElements = element.select(extractionConfiguration.getSelector());

        if (selectedElements.size() > 1) {
            throw new IllegalArgumentException("Found more than one description list matching css selector.");
        } else if (selectedElements.isEmpty()) {
            return null;
        }

        final List<Element> descriptionListElements = selectedElements.getFirst().children();
        final Map<String, Object> result = new HashMap<>();

        for (final DescriptionListExtractionDataPointConfiguration dataPointConfiguration : extractionConfiguration.getDataPoints()) {
            final Object data = extractDescriptionListData(descriptionListElements, dataPointConfiguration.getDtValue());
            result.put(dataPointConfiguration.getField(), data);
        }

        return result;
    }

    /**
     * Extracts the data from a description list for a matching dt value.
     *
     * @param descriptionListElements list of elements in the description list.
     * @param dtValue                 the value of the dt tag to match.
     * @return The extracted data from the dd element.
     */
    private Object extractDescriptionListData(final List<Element> descriptionListElements,
                                              final String dtValue) {
        boolean matched = false;

        for (final Element descriptionListElement : descriptionListElements) {
            if (descriptionListElement.tag().getName().equals("dt") && dtValue.equals(descriptionListElement.text())) {
                matched = true;
                continue;
            }

            if (matched && descriptionListElement.tag().getName().equals("dd")) {
                return descriptionListElement.text();
            }
        }

        return null;
    }

    /**
     * Not implemented yet, this is scheduled to be implemented in v1.1
     */
    private Map<String, Object> extractData(final Element element,
                                            final ImageExtractionConfiguration extractionConfiguration) {
        return Map.of();
    }

    /**
     * Extracts text data from {@link Elements}
     *
     * @param element                 the elements to extract the data from.
     * @param extractionConfiguration the configuration of how to extract the text.
     * @return extracted text stored under its respective field.
     */
    private Map<String, Object> extractData(final Element element,
                                            final TextExtractionConfiguration extractionConfiguration) {
        final Elements selectedElements = element.select(extractionConfiguration.getSelector());

        return Map.of(
                extractionConfiguration.getField(),
                selectedElements.text()
        );
    }

    private ScrapingResult scrapeJson(final URL url,
                                      final HttpResult httpResult,
                                      final ScrapingConfiguration scrapingProperties) {
        validateIsJson(url, httpResult);
        final JsonNode document = parseJson(httpResult);

        final List<JsonNode> items = selectItems(document, scrapingProperties.getItemSelector());
        logger.debug("Found " + items.size() + " in document");

        final List<Map<String, Object>> result = items.stream()
                .map(item -> extractData(item, scrapingProperties.getExtractionConfigurations()))
                .toList();

        return new ScrapingResult(
                decodeBody(httpResult),
                result
        );
    }

    /**
     * The accepted content types are application/json, any application/*+json type, or no content type at all.
     *
     * @param url        the url of the page.
     * @param httpResult the response for the page.
     * @throws IllegalStateException when the content type is not JSON.
     */
    private void validateIsJson(final URL url,
                                final HttpResult httpResult) {
        final String contentType = httpResult.getContentType();
        if (contentType != null && !JSON_CONTENT_TYPE.matcher(contentType).matches()) {
            throw new IllegalStateException("Failed to retrieve page " + url + ": unsupported content type " + contentType + " for JSON.");
        }
    }

    private JsonNode parseJson(final HttpResult httpResult) {
        try {
            final JsonNode document = (JsonNode) jsonPathConfiguration.jsonProvider().parse(httpResult.getBody());
            if (document == null || document.isMissingNode()) {
                throw new IllegalStateException("Failed to parse JSON " + httpResult.getUri() + ": the body is empty.");
            }

            return document;
        } catch (final InvalidJsonException e) {
            throw new IllegalStateException("Failed to parse JSON " + httpResult.getUri() + ".", e);
        }
    }

    /**
     * Every match is one item. Elements selected by a trailing [*] are used as they are. Other matches that aren't
     * objects are skipped, unless none are: a forgotten [*] then fails instead of giving items without data. A missing or
     * null value gives no items.
     *
     * @throws IllegalStateException when an item selector without a trailing [*] selects values, but no objects.
     */
    private List<JsonNode> selectItems(final JsonNode document,
                                       final String itemSelector) {
        final JsonPath itemPath = JsonPath.compile(itemSelector);
        final JsonNode result = read(document, itemPath);
        final List<JsonNode> selected = itemPath.isDefinite() ? List.of(result) : result.valueStream().toList();
        if (itemSelector.endsWith(ALL_ELEMENTS)) {
            return selected;
        }

        final List<JsonNode> matches = selected.stream()
                .filter(match -> !match.isNull())
                .toList();
        final List<JsonNode> items = matches.stream()
                .filter(JsonNode::isObject)
                .toList();

        if (items.isEmpty() && !matches.isEmpty()) {
            throw createNoObjectsSelectedException(matches.getFirst(), itemSelector);
        }

        final int skippedMatches = matches.size() - items.size();
        if (skippedMatches > 0) {
            logger.warn("Skipped " + skippedMatches + " of " + matches.size() + " matches of item selector '" + itemSelector
                    + "' because they are not objects.");
        }

        return items;
    }

    private IllegalStateException createNoObjectsSelectedException(final JsonNode match,
                                                                   final String itemSelector) {
        if (match.isArray()) {
            return new IllegalStateException("Item selector '" + itemSelector + "' selected an array, use '" + itemSelector
                    + "[*]' to select its elements.");
        }

        return new IllegalStateException("Item selector '" + itemSelector + "' must select objects, but selected a "
                + match.getNodeType() + ".");
    }

    /**
     * Extracts the configured values from a JSON item. A value keeps its JSON type.
     *
     * @param item                    the item to extract the data from.
     * @param dataPointConfigurations the configurations containing the paths of the values.
     * @return the extracted values stored under their configured fields.
     */
    private Map<String, Object> extractData(final JsonNode item,
                                            final List<ExtractionConfiguration> dataPointConfigurations) {
        final Map<String, Object> result = new HashMap<>();

        for (final ExtractionConfiguration dataPointConfiguration : dataPointConfigurations) {
            final JsonExtractionConfiguration jsonExtractionConfiguration = (JsonExtractionConfiguration) dataPointConfiguration;

            result.put(
                    jsonExtractionConfiguration.getField(),
                    extractValue(item, jsonExtractionConfiguration.getPath())
            );
        }

        return result;
    }

    private Object extractValue(final JsonNode item,
                                final String path) {
        return convert(read(item, JsonPath.compile(path)), Object.class);
    }

    /**
     * A definite path gives the value, or null when it is missing. Any other path, such as one with a wildcard, always
     * gives an array of all matches, so the type of a field doesn't depend on the number of matches.
     */
    private JsonNode read(final JsonNode node,
                          final JsonPath path) {
        try {
            final Object value = path.read((Object) node, jsonPathConfiguration);
            // JSON null and functions such as length() give a plain Java value instead of a node
            return value == null ? JsonNodeFactory.instance.nullNode() : convert(value, JsonNode.class);
        } catch (final PathNotFoundException exception) {
            return path.isDefinite() ? JsonNodeFactory.instance.nullNode() : JsonNodeFactory.instance.arrayNode();
        }
    }

    private <T> T convert(final Object value,
                          final Class<T> targetType) {
        return jsonPathConfiguration.mappingProvider().map(value, targetType, jsonPathConfiguration);
    }

    /**
     * Stores the source as the received text rather than re-serialized JSON, so it matches the response.
     */
    private String decodeBody(final HttpResult httpResult) {
        final Charset charset = httpResult.getCharset() == null ? UTF_8 : Charset.forName(httpResult.getCharset());
        return new String(httpResult.getBody(), charset);
    }
}
