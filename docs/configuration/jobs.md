# Jobs

Jobs contain the scraping configuration for all tasks that belong to that job. Per job the configuration is the same for
all tasks. A job defines:
- what URLs should be scraped
- how pages should be scraped
- how execution should be configured

Each configured URL becomes an individual scraping task during execution.

This way of configuring jobs is mainly offered for ease of use, there is also a complete REST API 
for managing jobs which is more suited for a production environment. See the [Jobs API](../api_specs/job_api.yaml).

Jobs configured here are saved when the application starts, but they are not started automatically. Start a job
through the [Execution API](../api_specs/execution_api.yaml) with `POST /jobs/{jobId}/executions`.

A job is identified by its name. If a job with the same name already exists, including one created through the REST
API, it is replaced on every startup. This lets you change a job by editing its configuration here, without renaming
it. Replacing a job also removes the records of its previous executions, and the job gets a new id.

# Contents

* [Configuration](#configuration)
  * [Name](#belugajobsname)
    * [beluga.jobs[].name](#belugajobsname)
  * [Urls](#urls)
    * [beluga.jobs[].url.urls](#belugajobsurlurls)
    * [beluga.jobs[].url.url-file](#belugajobsurlurl-file)
  * [Execution configuration](#execution-configuration)
    * [beluga.jobs[].execution.tasks-per-second](#belugajobsexecutiontasks-per-second)
  * [Scraping configuration](#scraping-configuration)
    * [beluga.jobs[].scraping.format](#belugajobsscrapingformat)
    * [beluga.jobs[].scraping.item-selector](#belugajobsscrapingitem-selector)
    * [beluga.jobs[].scraping.store-source](#belugajobsscrapingstore-source)
  * [Data point configuration](#data-point-configuration)
    * [Supported data points per format](#supported-data-points-per-format)
    * [beluga.jobs[].scraping.data-points[]](#belugajobsscrapingdata-points)
  * [Attribute data point configuration](#attribute-data-point-configuration)
    * [beluga.jobs[].scraping.data-points[].attribute.selector](#belugajobsscrapingdata-pointsattributeselector)
    * [beluga.jobs[].scraping.data-points[].attribute.field](#belugajobsscrapingdata-pointsattributefield)
    * [beluga.jobs[].scraping.data-points[].attribute.attribute](#belugajobsscrapingdata-pointsattributeattribute)
  * [Description list data point configuration](#description-list-data-point-configuration)
    * [beluga.jobs[].scraping.data-points[].description-list.selector](#belugajobsscrapingdata-pointsdescription-listselector)
    * [beluga.jobs[].scraping.data-points[].description-list.data-points[].dt-value](#belugajobsscrapingdata-pointsdescription-listdata-pointsdt-value)
    * [beluga.jobs[].scraping.data-points[].description-list.data-points[].field](#belugajobsscrapingdata-pointsdescription-listdata-pointsfield)
  * [HTML data point configuration](#html-data-point-configuration)
    * [beluga.jobs[].scraping.data-points[].html.selector](#belugajobsscrapingdata-pointshtmlselector)
    * [beluga.jobs[].scraping.data-points[].html.field](#belugajobsscrapingdata-pointshtmlfield)
  * [Image data point configuration](#image-data-point-configuration)
    * [beluga.jobs[].scraping.data-points[].image](#belugajobsscrapingdata-pointsimage)
  * [JSON data point configuration](#json-data-point-configuration)
    * [JSONPath syntax](#jsonpath-syntax)
    * [beluga.jobs[].scraping.data-points[].json.path](#belugajobsscrapingdata-pointsjsonpath)
    * [beluga.jobs[].scraping.data-points[].json.field](#belugajobsscrapingdata-pointsjsonfield)
  * [Text data point configuration](#text-data-point-configuration)
    * [beluga.jobs[].scraping.data-points[].text.selector](#belugajobsscrapingdata-pointstextselector)
    * [beluga.jobs[].scraping.data-points[].text.field](#belugajobsscrapingdata-pointstextfield)
* [Example](#example)

# Configuration

## Name
### `beluga.jobs[].name`
- **Type:** string
- **Required:** true
- **Description:** The name of the job
- **Constraints:** Must be unique across all jobs. An existing job with the same name is replaced at startup.

## Urls
Configure either `urls` or `url-file`. When `urls` contains at least one URL, `url-file` is ignored.

### `beluga.jobs[].url.urls`
- **Type:** list of URLs
- **Required:** false
- **Description:** URLs to scrape

### `beluga.jobs[].url.url-file`
- **Type:** string
- **Required:** false
- **Description:** Path to file containing URLs
- **Constraints:** Each URL must be on a separate line

## Execution configuration

### `beluga.jobs[].execution.tasks-per-second`
- **Type:** number
- **Required:** false
- **Default:** 1
- **Constraints:** Has to be positive and not zero.
- **Description:** Amount of tasks that are allowed to execute per second. Fractions are allowed, for example `0.5`
  starts one task every two seconds.

## Scraping configuration

### `beluga.jobs[].scraping.format`
- **Type:** `HTML` or `JSON`
- **Required:** false
- **Default:** `HTML`
- **Description:** The format of the pages. It decides how `item-selector` is read and which data points are allowed,
  see [Supported data points per format](#supported-data-points-per-format).

### `beluga.jobs[].scraping.item-selector`
- **Type:** string
- **Required:** true
- **Description:** Selects the items to extract data from.
  - `HTML`: a CSS selector. Every matching element is an item.
  - `JSON`: a [JSONPath](#jsonpath-syntax) such as `$.data.products[*]`. Every match is an item, so end the
    path with `[*]` to get one item per array element. A path to an object, such as `$` for the whole response, gives
    one item. A missing or `null` value gives no items.
- **Constraints:** Must not be blank, and must be a valid JSONPath for `JSON`. When it doesn't end with `[*]`, matches
  that aren't objects are skipped with a warning in the log, and the task fails if none of the matches are objects.

### `beluga.jobs[].scraping.store-source`
- **Type:** boolean
- **Required:** false
- **Default:** true
- **Description:** Whether the source document of each task is stored next to `data.json`: as `source.html` for
  `HTML`, and as `source.json` for `JSON`. Set it to `false` to save storage when you only need the extracted data.

## Data point configuration

### Supported data points per format
The [format](#belugajobsscrapingformat) of a job decides which data points it can use. Using a data point that the
format does not support fails startup.

| Data point | `HTML` | `JSON` |
|---|---|---|
| [`attribute`](#attribute-data-point-configuration) | ✓ | |
| [`description-list`](#description-list-data-point-configuration) | ✓ | |
| [`html`](#html-data-point-configuration) | ✓ | |
| [`image`](#image-data-point-configuration) | ✓ | |
| [`json`](#json-data-point-configuration) | | ✓ |
| [`text`](#text-data-point-configuration) | ✓ | |

### `beluga.jobs[].scraping.data-points[]`
- **Type:** list
- **Description:** The data to extract from each item. Each data point configures **exactly one** of the extraction
  types below by setting its block: `attribute`, `description-list`, `html`, `image`, `json` or `text`. There is no
  separate `type` property. Configuring no block, or more than one block, in the same data point fails startup with a
  descriptive error.

## Attribute data point configuration
Extracts the value of an attribute of the selected element.

### `beluga.jobs[].scraping.data-points[].attribute.selector`
- **Type:** string
- **Required:** true
- **Description:** CSS selector, relative to the item, of the element to extract the data from

### `beluga.jobs[].scraping.data-points[].attribute.field`
- **Type:** string
- **Required:** true
- **Description:** Name of the property in the results

### `beluga.jobs[].scraping.data-points[].attribute.attribute`
- **Type:** string
- **Required:** true
- **Description:** Name of the attribute from which to retrieve the value

## Description list data point configuration
Extracts values from a description list (`dl`). Each configured data point matches a `dt` element by its text and stores
the text of the `dd` element that follows it.

### `beluga.jobs[].scraping.data-points[].description-list.selector`
- **Type:** string
- **Required:** true
- **Description:** CSS selector, relative to the item, of the description list element

### `beluga.jobs[].scraping.data-points[].description-list.data-points[]`
- **Type:** list
- **Required:** true
- **Constraints:** Must contain at least one data point

### `beluga.jobs[].scraping.data-points[].description-list.data-points[].dt-value`
- **Type:** string
- **Required:** true
- **Description:** The value to match of the dt HTML tag

### `beluga.jobs[].scraping.data-points[].description-list.data-points[].field`
- **Type:** string
- **Required:** true
- **Description:** Name of the property in the results

## HTML data point configuration
Extracts the HTML of the selected element.

### `beluga.jobs[].scraping.data-points[].html.selector`
- **Type:** string
- **Required:** true
- **Description:** CSS selector, relative to the item, of the element to extract the data from

### `beluga.jobs[].scraping.data-points[].html.field`
- **Type:** string
- **Required:** true
- **Description:** Name of the property in the results

## Image data point configuration

### `beluga.jobs[].scraping.data-points[].image`
- **Type:** empty block
- **Description:** Extracts an image. It has no settings, so configure it as an empty block: `image: {}`

## JSON data point configuration
Extracts a value from a JSON item. Only allowed, and required, when the format is `JSON`. The value keeps its JSON type
(string, number, boolean, object or array), and a path to a single value that isn't found is stored as `null`.

JSON responses are fetched from `application/json` or `application/*+json` content types, or when the content type is
missing. Any other content type, or a body that isn't valid JSON, fails the task.

### JSONPath syntax
Item selectors and paths of JSON jobs are JSONPaths as supported by [Jayway JsonPath](https://github.com/json-path/JsonPath).
They must start with `$`: the response for `item-selector`, the item for `path`. The most common syntax:

| Syntax | Selects |
|---|---|
| `$` | The root |
| `.name` or `['some-name']` | A property |
| `[0]` | An array element, counted from 0 |
| `[*]` | All elements of an array, or all property values of an object |
| `[?(@.price > 10)]` | The array elements that match a filter |

### `beluga.jobs[].scraping.data-points[].json.path`
- **Type:** string
- **Required:** true
- **Description:** [JSONPath](#jsonpath-syntax) of the value to extract, where `$` is the item, such as
  `$.price` or `$.images[0].url`. A path that can match several values, such as `$.images[*].url`, always gives a list of all matches,
  which is empty when there are none.
- **Constraints:** Must be a valid JSONPath

### `beluga.jobs[].scraping.data-points[].json.field`
- **Type:** string
- **Required:** true
- **Description:** Name of the property in the results

## Text data point configuration
Extracts the text of the selected element.

### `beluga.jobs[].scraping.data-points[].text.selector`
- **Type:** string
- **Required:** true
- **Description:** CSS selector, relative to the item, of the element to extract the data from

### `beluga.jobs[].scraping.data-points[].text.field`
- **Type:** string
- **Required:** true
- **Description:** Name of the property in the results

# Example
```yaml
beluga:
  jobs:
    - name: job_name
      url:
        url-file: "/mounted/file_containing_urls.txt"
      execution:
        tasks-per-second: 1
      scraping:
        item-selector: "div.product"
        store-source: true
        data-points:
          - text:
              selector: p.price
              field: price
          - attribute:
              selector: a.details
              field: link
              attribute: href
          - html:
              selector: div.description
              field: description
          - image: {}
          - description-list:
              selector: dl.specifications
              data-points:
                - dt-value: Color
                  field: color
```

A job that scrapes a JSON API:
```yaml
beluga:
  jobs:
    - name: json_job_name
      url:
        url-file: "/mounted/file_containing_api_urls.txt"
      scraping:
        format: JSON
        item-selector: "$.data.products[*]"
        data-points:
          - json:
              path: "$.name"
              field: name
          - json:
              path: "$.price.amount"
              field: price
```
